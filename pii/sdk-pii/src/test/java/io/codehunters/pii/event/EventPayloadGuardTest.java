package io.codehunters.pii.event;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.codehunters.pii.config.PiiProperties;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class EventPayloadGuardTest {

  private static final String PLANTED = "pii-event-7c41";
  private static final int MAX_LENGTH = 16;

  private final EventPayloadGuard guard =
      new EventPayloadGuard(
          JsonMapper.builder().build(),
          new PiiProperties.Event(List.of("value", "rawText"), MAX_LENGTH));

  @Test
  void should_pass_when_payload_has_no_denied_field_and_short_strings() {
    Placed placed = new Placed("doc-1", new Document("BANK_STATEMENT", 3), List.of("a", "b"));

    assertThatCode(() -> guard.check(placed)).doesNotThrowAnyException();
  }

  @Test
  void should_throw_naming_field_path_when_payload_has_a_denied_field() {
    Map<String, Object> payload = Map.of("document", Map.of("value", PLANTED));

    assertThatThrownBy(() -> guard.check(payload))
        .isInstanceOf(PiiGuardViolation.class)
        .hasMessage("payload field $.document.value is not allowed")
        .message()
        .doesNotContain(PLANTED);
  }

  @Test
  void should_throw_naming_field_path_when_a_string_exceeds_max_length() {
    String longText = PLANTED + "-0123456789";
    Map<String, Object> payload = Map.of("summary", longText);

    assertThatThrownBy(() -> guard.check(payload))
        .isInstanceOf(PiiGuardViolation.class)
        .hasMessage("payload field $.summary exceeds 16 characters")
        .message()
        .doesNotContain(PLANTED);
  }

  @Test
  void should_inspect_nested_objects_and_arrays_when_checking_payload() {
    Map<String, Object> payload =
        Map.of("pages", List.of(Map.of("n", 1), Map.of("lines", List.of(Map.of("rawText", 7)))));

    assertThatThrownBy(() -> guard.check(payload))
        .isInstanceOf(PiiGuardViolation.class)
        .hasMessage("payload field $.pages[1].lines[0].rawText is not allowed");
  }

  @Test
  void should_name_the_array_element_when_a_long_string_sits_in_an_array() {
    List<String> payload = List.of("ok", PLANTED + PLANTED);

    assertThatThrownBy(() -> guard.check(payload))
        .isInstanceOf(PiiGuardViolation.class)
        .hasMessage("payload field $[1] exceeds 16 characters")
        .message()
        .doesNotContain(PLANTED);
  }

  @Test
  void should_check_a_bare_string_when_payload_is_one() {
    assertThatThrownBy(() -> guard.check(PLANTED + PLANTED))
        .isInstanceOf(PiiGuardViolation.class)
        .hasMessage("payload field $ exceeds 16 characters");
  }

  @Test
  void should_fail_closed_when_payload_is_null() {
    assertThatThrownBy(() -> guard.check(null)).isInstanceOf(NullPointerException.class);
  }

  record Placed(String documentId, Document document, List<String> tags) {}

  record Document(String type, int pages) {}
}
