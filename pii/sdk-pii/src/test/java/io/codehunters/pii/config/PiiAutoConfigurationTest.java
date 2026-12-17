package io.codehunters.pii.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.codehunters.pii.event.EventPayloadGuard;
import io.codehunters.pii.event.PiiGuardViolation;
import io.codehunters.pii.log.Redactor;
import io.codehunters.pii.span.PiiScrubbingSpanFilter;
import io.micrometer.tracing.exporter.SpanFilter;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.annotation.ImportCandidates;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import tools.jackson.databind.json.JsonMapper;

class PiiAutoConfigurationTest {

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(PiiAutoConfiguration.class));

  @Test
  void should_register_span_filter_when_micrometer_tracing_is_on_the_classpath() {
    runner.run(
        context ->
            assertThat(context.getBean(SpanFilter.class))
                .isInstanceOf(PiiScrubbingSpanFilter.class));
  }

  @Test
  void should_skip_span_filter_when_micrometer_tracing_is_absent() {
    runner
        .withClassLoader(new FilteredClassLoader(SpanFilter.class))
        .run(context -> assertThat(context).doesNotHaveBean(PiiScrubbingSpanFilter.class));
  }

  @Test
  void should_keep_the_application_filter_when_one_is_defined() {
    PiiScrubbingSpanFilter custom = new PiiScrubbingSpanFilter(List.of("custom"));

    runner
        .withBean(PiiScrubbingSpanFilter.class, () -> custom)
        .run(context -> assertThat(context.getBean(PiiScrubbingSpanFilter.class)).isSameAs(custom));
  }

  @Test
  void should_not_register_anything_when_codehunters_pii_enabled_is_false() {
    runner
        .withPropertyValues("codehunters.pii.enabled=false")
        .run(
            context -> {
              assertThat(context).doesNotHaveBean(PiiScrubbingSpanFilter.class);
              assertThat(context).doesNotHaveBean(PiiProperties.class);
            });
  }

  @Test
  void should_bind_defaults_when_no_property_is_set() {
    runner.run(
        context -> {
          PiiProperties properties = context.getBean(PiiProperties.class);
          assertThat(properties.enabled()).isTrue();
          assertThat(properties.span().allowedKeys()).isEmpty();
          assertThat(properties.log().extraPatterns()).isEmpty();
          assertThat(properties.event().deniedFields())
              .containsExactly("value", "rawText", "text", "content", "ocrText");
          assertThat(properties.event().maxStringLength()).isEqualTo(1024);
        });
  }

  @Test
  void should_bind_service_values_when_properties_are_set() {
    runner
        .withPropertyValues(
            "codehunters.pii.span.allowed-keys=provider,document_type",
            "codehunters.pii.event.denied-fields=iban",
            "codehunters.pii.event.max-string-length=64")
        .run(
            context -> {
              PiiProperties properties = context.getBean(PiiProperties.class);
              assertThat(properties.span().allowedKeys())
                  .containsExactly("provider", "document_type");
              assertThat(properties.event().deniedFields()).containsExactly("iban");
              assertThat(properties.event().maxStringLength()).isEqualTo(64);
            });
  }

  @Test
  void should_fail_startup_when_max_string_length_is_not_positive() {
    runner
        .withPropertyValues("codehunters.pii.event.max-string-length=0")
        .run(context -> assertThat(context).hasFailed());
  }

  @Test
  void should_list_the_auto_configuration_when_boot_reads_the_imports_file() {
    ImportCandidates candidates =
        ImportCandidates.load(AutoConfiguration.class, getClass().getClassLoader());

    assertThat(candidates.getCandidates()).contains(PiiAutoConfiguration.class.getName());
  }

  @Test
  void should_register_the_redactor_with_extra_patterns_when_they_are_set() {
    runner
        .withPropertyValues("codehunters.pii.log.extra-patterns=CASE-[0-9]{3}")
        .run(
            context ->
                assertThat(context.getBean(Redactor.class).redact("CASE-123"))
                    .isEqualTo("[REDACTED]"));
  }

  @Test
  void should_register_the_event_guard_when_a_json_mapper_bean_exists() {
    runner
        .withBean(JsonMapper.class, () -> JsonMapper.builder().build())
        .run(context -> assertThat(context).hasSingleBean(EventPayloadGuard.class));
  }

  @Test
  void should_skip_the_event_guard_when_no_json_mapper_bean_exists() {
    runner.run(context -> assertThat(context).doesNotHaveBean(EventPayloadGuard.class));
  }

  @Test
  void should_skip_the_event_guard_when_jackson_is_absent() {
    runner
        .withClassLoader(new FilteredClassLoader(JsonMapper.class))
        .run(context -> assertThat(context).doesNotHaveBean(EventPayloadGuard.class));
  }

  @Test
  void should_not_register_log_or_event_beans_when_codehunters_pii_enabled_is_false() {
    runner
        .withBean(JsonMapper.class, () -> JsonMapper.builder().build())
        .withPropertyValues("codehunters.pii.enabled=false")
        .run(
            context -> {
              assertThat(context).doesNotHaveBean(Redactor.class);
              assertThat(context).doesNotHaveBean(EventPayloadGuard.class);
            });
  }

  @Test
  void should_keep_default_denied_fields_when_the_service_adds_one() {
    runner
        .withBean(JsonMapper.class, () -> JsonMapper.builder().build())
        .withPropertyValues("codehunters.pii.event.denied-fields[0]=iban")
        .run(
            context -> {
              EventPayloadGuard guard = context.getBean(EventPayloadGuard.class);
              assertThatThrownBy(() -> guard.check(Map.of("ocrText", 1)))
                  .isInstanceOf(PiiGuardViolation.class);
              assertThatThrownBy(() -> guard.check(Map.of("iban", 1)))
                  .isInstanceOf(PiiGuardViolation.class);
            });
  }
}
