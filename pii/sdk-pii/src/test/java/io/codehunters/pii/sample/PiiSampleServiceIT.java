package io.codehunters.pii.sample;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.joran.JoranConfigurator;
import io.codehunters.pii.event.PiiGuardViolation;
import io.codehunters.pii.sample.document.SampleDocumentValue;
import io.codehunters.pii.testing.LogCapture;
import io.codehunters.pii.testing.OutboxLeakScan;
import io.codehunters.pii.testing.PlantedValues;
import io.codehunters.pii.testing.SpanCapture;
import io.micrometer.tracing.exporter.SpanExportingPredicate;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.export.SpanExporter;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.tracing.test.autoconfigure.AutoConfigureTracing;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Success criterion 4 (D-17): the sample service logs, traces and publishes a planted document
 * value, and the sdk-pii-test scans find it on none of the three outbound channels. Spans are read
 * on the real export path, after Boot applies the sdk-pii span filter; the outbox is read from
 * PostgreSQL with the jdbc module's reference DDL; logs are read as raw Logback events, and the
 * console output is checked in both log mechanisms (structured ECS and {@code %piiMsg}).
 */
@SpringBootTest(
    classes = SampleApplication.class,
    properties = {
      "spring.application.name=pii-sample",
      "management.tracing.sampling.probability=1.0",
      "codehunters.outbox.scheduling.enabled=false",
      "logging.structured.format.console=ecs"
    })
@AutoConfigureTracing
@Import(PiiSampleServiceIT.SpanCaptureConfig.class)
@ExtendWith(OutputCaptureExtension.class)
@Testcontainers
class PiiSampleServiceIT {

  private static final String REFERENCE_DDL =
      "db/migration/outbox/postgresql/outbox_message_create.sql";
  private static final String COUNT_ROWS = "SELECT count(*) FROM outbox_message";
  private static final String PII_MSG_CONFIG = "logback-piimsg.xml";
  private static final String PII_MSG_APPENDER = "PII_MSG_CONSOLE";

  /** Obviously fake account number, logged raw to prove the log-layer masking. */
  private static final String SYNTHETIC_ACCOUNT = "0000 1111 2222 3333";

  private static final Logger log = LoggerFactory.getLogger(PiiSampleServiceIT.class);

  @Container
  private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

  @Autowired private SampleIntakeService service;
  @Autowired private SampleOutboxAdapter outbox;
  @Autowired private SpanCapture spans;
  @Autowired private SdkTracerProvider tracerProvider;
  @Autowired private DataSource dataSource;

  private LogCapture logs;
  private JdbcClient jdbc;

  @DynamicPropertySource
  static void database(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
  }

  @BeforeAll
  static void loadSchema() {
    var schema = new DriverManagerDataSource();
    schema.setUrl(POSTGRES.getJdbcUrl());
    schema.setUsername(POSTGRES.getUsername());
    schema.setPassword(POSTGRES.getPassword());
    new ResourceDatabasePopulator(new ClassPathResource(REFERENCE_DDL)).execute(schema);
  }

  @BeforeEach
  void startCapture() {
    jdbc = JdbcClient.create(dataSource);
    jdbc.sql("TRUNCATE outbox_message").update();
    spans.arm();
    logs = LogCapture.start();
  }

  @AfterEach
  void stopCapture() {
    logs.close();
    spans.disarm();
    unloadPiiMessageConsole();
  }

  @Test
  void should_find_no_planted_value_on_any_channel_when_the_sample_takes_a_document_in() {
    String marker = PlantedValues.marker("document");
    List<String> markers = List.of(marker);

    service.intake(new SampleDocumentValue(marker));
    spans.flush(tracerProvider);

    logs.assertNoneContain(markers);
    spans.assertNoneContain(markers);
    new OutboxLeakScan(jdbc).assertClean(markers);
  }

  @Test
  void should_drop_the_raw_text_tag_when_the_intake_span_is_exported() {
    service.intake(new SampleDocumentValue(PlantedValues.marker("document")));
    spans.flush(tracerProvider);

    assertThat(spans.rawKeys()).contains(SampleIntakeService.TEXT_KEY);
    assertThat(spans.exported())
        .filteredOn(span -> span.getName().equals(SampleIntakeService.OBSERVATION))
        .isNotEmpty()
        .noneMatch(PiiSampleServiceIT::carriesTextKey);
  }

  @Test
  void should_write_one_outbox_row_when_the_payload_carries_ids_and_lengths_only() {
    service.intake(new SampleDocumentValue(PlantedValues.marker("document")));

    assertThat(rowCount()).isEqualTo(1L);
  }

  @Test
  void should_reject_the_payload_and_write_no_row_when_it_carries_a_denied_field() {
    String marker = PlantedValues.marker("document");
    long before = rowCount();

    var violation =
        assertThrows(
            PiiGuardViolation.class,
            () ->
                outbox.publish(
                    SampleIntakeService.TOPIC, new DeniedPayload(UUID.randomUUID(), marker)));

    assertThat(violation.getMessage()).contains("$.value").doesNotContain(marker);
    assertThat(rowCount()).isEqualTo(before);
  }

  @Test
  void should_mask_a_raw_account_number_when_the_console_writes_structured_ecs(
      CapturedOutput output) {
    log.info("Careless line with account {}", SYNTHETIC_ACCOUNT);

    assertThat(output.getOut())
        .contains("\"@timestamp\"")
        .contains("[REDACTED]")
        .doesNotContain(SYNTHETIC_ACCOUNT);
  }

  // Boot initializes Logback once per JVM, so a second context cannot switch to a pattern layout;
  // the documented logback-spring.xml fragment is loaded on top of the running configuration.
  @Test
  void should_mask_a_raw_account_number_when_the_pattern_writes_pii_msg(CapturedOutput output)
      throws Exception {
    loadPiiMessageConsole();

    log.info("Careless line with account {}", SYNTHETIC_ACCOUNT);

    assertThat(output.getOut())
        .contains("piimsg-layout")
        .contains("[REDACTED]")
        .doesNotContain(SYNTHETIC_ACCOUNT);
  }

  private static void loadPiiMessageConsole() throws Exception {
    var configurator = new JoranConfigurator();
    configurator.setContext((LoggerContext) LoggerFactory.getILoggerFactory());
    configurator.doConfigure(new ClassPathResource(PII_MSG_CONFIG).getURL());
  }

  private static void unloadPiiMessageConsole() {
    var root =
        ((LoggerContext) LoggerFactory.getILoggerFactory())
            .getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
    Optional.ofNullable(root.getAppender(PII_MSG_APPENDER))
        .ifPresent(
            appender -> {
              root.detachAppender(appender);
              appender.stop();
            });
  }

  private long rowCount() {
    return jdbc.sql(COUNT_ROWS).query(Long.class).single();
  }

  private static boolean carriesTextKey(SpanData span) {
    return span.getAttributes().get(AttributeKey.stringKey(SampleIntakeService.TEXT_KEY)) != null;
  }

  /**
   * A payload that breaks the rule: it carries the text under a denied field name.
   *
   * @param documentId the document's id
   * @param value the document text
   */
  record DeniedPayload(UUID documentId, String value) {}

  /** Registers the span capture on Boot's export path. */
  @TestConfiguration(proxyBeanMethods = false)
  static class SpanCaptureConfig {

    @Bean
    SpanCapture spanCapture() {
      return new SpanCapture();
    }

    @Bean
    SpanExporter recordingSpanExporter(SpanCapture capture) {
      return capture.exporter();
    }

    @Bean
    SpanExportingPredicate rawKeyInventory(SpanCapture capture) {
      return capture.inventory();
    }
  }
}
