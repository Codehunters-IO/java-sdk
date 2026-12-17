package io.codehunters.pii.testing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.opentest4j.AssertionFailedError;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Runs the outbox scan against the jdbc module's PostgreSQL reference DDL. */
@Testcontainers
class OutboxLeakScanPostgresIT {

  private static final String REFERENCE_DDL =
      "db/migration/outbox/postgresql/outbox_message_create.sql";
  private static final String SIDE_TABLE_DDL =
      "CREATE TABLE side_event (id INT PRIMARY KEY, body BYTEA, headers JSONB, seq INT)";
  private static final String MIXED_CASE_DDL = "CREATE TABLE mixed_case (\"Payload\" TEXT)";
  private static final String EMPTY_TABLE_DDL =
      "CREATE TABLE empty_event (id INT PRIMARY KEY, body TEXT)";
  private static final String INSERT_OUTBOX =
      "INSERT INTO outbox_message (id, origin, topic, payload, status, occurred_at) "
          + "VALUES (:id, 'ocr', 'document.extracted', :payload, 'PENDING', now())";
  private static final String CLEAN = "pii-name-00000000-fake-0000-0000-00000000000e";
  private static final String LEAKED = "pii-iban-00000000-fake-0000-0000-00000000000f";
  private static final List<String> MARKERS = List.of(CLEAN, LEAKED);

  @Container
  private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

  private static JdbcClient jdbc;

  @BeforeAll
  static void loadSchema() {
    DataSource dataSource = dataSource();
    new ResourceDatabasePopulator(new ClassPathResource(REFERENCE_DDL)).execute(dataSource);
    jdbc = JdbcClient.create(dataSource);
    jdbc.sql(SIDE_TABLE_DDL).update();
    jdbc.sql(MIXED_CASE_DDL).update();
    jdbc.sql(EMPTY_TABLE_DDL).update();
  }

  @BeforeEach
  void truncate() {
    jdbc.sql("TRUNCATE outbox_message, side_event").update();
  }

  @Test
  void should_report_table_column_and_marker_index_when_marker_is_in_outbox_payload() {
    insertOutbox("{\"holder\":\"" + LEAKED + "\"}");

    var findings = new OutboxLeakScan(jdbc).findings(MARKERS);

    assertThat(findings).containsExactly("outbox_message.payload:#1");
  }

  @Test
  void should_fail_without_echoing_the_marker_when_the_outbox_leaks() {
    insertOutbox("{\"holder\":\"" + LEAKED + "\"}");
    var scan = new OutboxLeakScan(jdbc);

    var error = catchThrowableOfType(AssertionFailedError.class, () -> scan.assertClean(MARKERS));

    assertThat(error.getMessage()).isEqualTo("outbox channel leaks: [outbox_message.payload:#1]");
    assertThat(error.getMessage()).doesNotContain(LEAKED);
  }

  @Test
  void should_report_nothing_when_outbox_rows_are_clean() {
    insertOutbox("{\"holder\":\"<masked>\"}");
    var scan = new OutboxLeakScan(jdbc);

    assertThat(scan.findings(MARKERS)).isEmpty();
    scan.assertClean(MARKERS);
  }

  @Test
  void should_scan_bytea_and_jsonb_columns_when_the_table_is_named() {
    jdbc.sql("INSERT INTO side_event VALUES (1, convert_to(:body, 'UTF8'), :headers::jsonb, 1)")
        .param("body", "raw " + CLEAN)
        .param("headers", "{\"h\":\"" + LEAKED + "\"}")
        .update();

    var findings = new OutboxLeakScan(jdbc, "side_event").findings(MARKERS);

    assertThat(findings).containsExactly("side_event.body:#0", "side_event.headers:#1");
  }

  @Test
  void should_reject_identifier_when_a_scanned_column_name_is_not_a_plain_identifier() {
    var scan = new OutboxLeakScan(jdbc, "mixed_case");

    assertThatIllegalArgumentException()
        .isThrownBy(() -> scan.findings(MARKERS))
        .withMessage("identifier must match [a-z_][a-z0-9_]*");
  }

  @Test
  void should_refuse_to_pass_when_the_table_has_no_scannable_column() {
    var scan = new OutboxLeakScan(jdbc, "no_such_table");

    assertThatIllegalStateException()
        .isThrownBy(() -> scan.findings(MARKERS))
        .withMessage("no_such_table has no text, jsonb or bytea column in the current schema");
  }

  @Test
  void should_fail_when_the_outbox_table_has_no_row() {
    var scan = new OutboxLeakScan(jdbc, "empty_event");

    var error = catchThrowableOfType(AssertionFailedError.class, () -> scan.assertClean(MARKERS));

    assertThat(error).isNotNull();
    assertThat(error.getMessage()).isEqualTo("outbox channel has no row");
  }

  private static void insertOutbox(String payload) {
    jdbc.sql(INSERT_OUTBOX).param("id", UUID.randomUUID()).param("payload", payload).update();
  }

  private static DataSource dataSource() {
    var ds = new DriverManagerDataSource();
    ds.setDriverClassName("org.postgresql.Driver");
    ds.setUrl(POSTGRES.getJdbcUrl());
    ds.setUsername(POSTGRES.getUsername());
    ds.setPassword(POSTGRES.getPassword());
    return ds;
  }
}
