package io.codehunters.pii.log;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.json.JsonWriter;
import org.springframework.boot.logging.structured.StructuredLoggingJsonMembersCustomizer;
import org.springframework.core.env.Environment;
import org.springframework.core.io.support.SpringFactoriesLoader;
import org.springframework.core.io.support.SpringFactoriesLoader.ArgumentResolver;
import org.springframework.mock.env.MockEnvironment;

class PiiStructuredLoggingCustomizerTest {

  private static final String MASK = "[REDACTED]";
  private static final String EMAIL = "jane.doe@example.test";
  private static final String TIMESTAMP = "2026-12-09T10:11:12.123Z";
  private static final String TRACE_ID = "0af76519123456789eb211c80319c0a1";

  @Test
  void should_mask_string_values_in_structured_json_members_when_customizer_is_applied() {
    String json = writerWith(new PiiStructuredLoggingCustomizer(new MockEnvironment())).apply();

    assertThat(json)
        .doesNotContain(EMAIL)
        .contains("\"message\":\"sent to " + MASK + "\"")
        .contains("\"note\":\"" + MASK + "\"");
  }

  @Test
  void should_keep_timestamps_and_trace_ids_when_customizer_is_applied() {
    String json = writerWith(new PiiStructuredLoggingCustomizer(new MockEnvironment())).apply();

    assertThat(json).contains(TIMESTAMP).contains(TRACE_ID).contains("\"count\":12345678901");
  }

  @Test
  void should_apply_extra_patterns_when_environment_sets_them() {
    MockEnvironment environment =
        new MockEnvironment().withProperty("codehunters.pii.log.extra-patterns[0]", "sent");

    String json = writerWith(new PiiStructuredLoggingCustomizer(environment)).apply();

    assertThat(json).contains("\"message\":\"" + MASK + " to " + MASK + "\"");
  }

  @Test
  void should_leave_values_untouched_when_codehunters_pii_enabled_is_false() {
    MockEnvironment environment =
        new MockEnvironment().withProperty("codehunters.pii.enabled", "false");

    String json = writerWith(new PiiStructuredLoggingCustomizer(environment)).apply();

    assertThat(json).contains(EMAIL);
  }

  @Test
  void should_be_loaded_with_the_environment_when_boot_reads_spring_factories() {
    List<StructuredLoggingJsonMembersCustomizer> customizers =
        SpringFactoriesLoader.forDefaultResourceLocation()
            .load(
                StructuredLoggingJsonMembersCustomizer.class,
                ArgumentResolver.of(Environment.class, new MockEnvironment()));

    assertThat(customizers).hasAtLeastOneElementOfType(PiiStructuredLoggingCustomizer.class);
  }

  private static Rendering writerWith(PiiStructuredLoggingCustomizer customizer) {
    JsonWriter<Map<String, Object>> writer =
        JsonWriter.of(
            members -> {
              members.add("@timestamp", event -> TIMESTAMP);
              members.add("traceId", event -> TRACE_ID);
              members.add("message", event -> "sent to " + EMAIL);
              members.add("count", event -> 12345678901L);
              members.add("mdc", event -> Map.of("note", EMAIL));
              customizer.customize(members);
            });
    return () -> writer.writeToString(Map.of());
  }

  @FunctionalInterface
  private interface Rendering {
    String apply();
  }
}
