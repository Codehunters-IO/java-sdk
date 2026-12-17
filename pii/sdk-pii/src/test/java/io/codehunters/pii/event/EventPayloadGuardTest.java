package io.codehunters.pii.event;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.codehunters.pii.config.PiiProperties;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.databind.util.RawValue;

class EventPayloadGuardTest {

  private static final String PLANTED = "pii-event-7c41";
  private static final int MAX_LENGTH = 16;
  private static final int WIDE_LENGTH = 1024;
  private static final String IBAN_KEY = "pii-iban-0b9f1c1e-0000-4000-8000-000000000001";
  private static final String IBAN_LIKE_KEY = "XX00TEST0000000000000000";
  private static final String NAME_KEY = "PlantedName";
  private static final String LONG_TEXT = "x".repeat(2000);

  private final JsonMapper jsonMapper = JsonMapper.builder().build();

  private final EventPayloadGuard guard =
      new EventPayloadGuard(
          jsonMapper, new PiiProperties.Event(List.of("value", "rawText"), MAX_LENGTH));

  private final EventPayloadGuard wideGuard =
      new EventPayloadGuard(jsonMapper, new PiiProperties.Event(List.of("iban"), WIDE_LENGTH));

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

  @Test
  void should_not_echo_a_map_key_when_a_violation_sits_under_it() {
    Map<String, Object> payload = Map.of("balances", Map.of(IBAN_KEY, Map.of("note", LONG_TEXT)));

    assertThatThrownBy(() -> wideGuard.check(payload))
        .isInstanceOf(PiiGuardViolation.class)
        .hasMessage("payload field $.balances.<key#0>.note exceeds 1024 characters")
        .message()
        .doesNotContain("pii-iban-");
  }

  @Test
  void should_number_the_placeholder_by_position_when_an_iban_like_key_is_second() {
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("documentId", "doc-1");
    payload.put(IBAN_LIKE_KEY, LONG_TEXT);

    assertThatThrownBy(() -> wideGuard.check(payload))
        .isInstanceOf(PiiGuardViolation.class)
        .hasMessage("payload field $.<key#1> exceeds 1024 characters")
        .message()
        .doesNotContain(IBAN_LIKE_KEY);
  }

  @Test
  void should_not_echo_an_upper_camel_key_when_a_violation_sits_under_it() {
    assertThatThrownBy(() -> wideGuard.check(Map.of(NAME_KEY, LONG_TEXT)))
        .isInstanceOf(PiiGuardViolation.class)
        .hasMessage("payload field $.<key#0> exceeds 1024 characters")
        .message()
        .doesNotContain(NAME_KEY);
  }

  @Test
  void should_not_echo_a_key_longer_than_40_characters() {
    assertThatThrownBy(() -> wideGuard.check(Map.of("k".repeat(41), LONG_TEXT)))
        .isInstanceOf(PiiGuardViolation.class)
        .hasMessage("payload field $.<key#0> exceeds 1024 characters");
  }

  @Test
  void should_echo_a_key_of_40_lower_case_characters() {
    String key = "k".repeat(40);

    assertThatThrownBy(() -> wideGuard.check(Map.of(key, LONG_TEXT)))
        .isInstanceOf(PiiGuardViolation.class)
        .hasMessage("payload field $." + key + " exceeds 1024 characters");
  }

  @Test
  void should_echo_ordinary_property_names_in_the_path() {
    Map<String, Object> payload =
        Map.of("documentId", Map.of("addressLine2", Map.of("page_count", LONG_TEXT)));

    assertThatThrownBy(() -> wideGuard.check(payload))
        .isInstanceOf(PiiGuardViolation.class)
        .hasMessage("payload field $.documentId.addressLine2.page_count exceeds 1024 characters");
  }

  @Test
  void should_echo_a_denied_key_when_it_is_an_identifier() {
    assertThatThrownBy(() -> wideGuard.check(Map.of("rawText", 1)))
        .isInstanceOf(PiiGuardViolation.class)
        .hasMessage("payload field $.rawText is not allowed");
  }

  @Test
  void should_reject_a_key_longer_than_the_limit_without_echoing_it() {
    Map<String, Object> payload = Map.of("document", Map.of(PLANTED + "-0123456789", 1));

    assertThatThrownBy(() -> guard.check(payload))
        .isInstanceOf(PiiGuardViolation.class)
        .hasMessage("payload key under $.document exceeds 16 characters")
        .message()
        .doesNotContain(PLANTED);
  }

  @Test
  void should_reject_a_denied_map_key_in_another_case_without_echoing_it() {
    assertThatThrownBy(() -> wideGuard.check(Map.of("RawText", 1)))
        .isInstanceOf(PiiGuardViolation.class)
        .hasMessage("payload field $.<key#0> is not allowed");
  }

  @ParameterizedTest
  @ValueSource(strings = {"ocr_text", "RAW_TEXT", "OcrText", "raw-text", "Value"})
  void should_reject_denied_names_regardless_of_case_and_separators(String key) {
    assertThatThrownBy(() -> wideGuard.check(Map.of(key, 1)))
        .isInstanceOf(PiiGuardViolation.class)
        .hasMessageEndingWith(" is not allowed");
  }

  @ParameterizedTest
  @ValueSource(strings = {"textLength", "contentType"})
  void should_pass_names_that_only_contain_a_denied_name(String key) {
    assertThatCode(() -> wideGuard.check(Map.of(key, 1))).doesNotThrowAnyException();
  }

  @Test
  void should_reject_binary_longer_than_the_limit() {
    assertThatThrownBy(() -> wideGuard.check(new Scan(new byte[2000])))
        .isInstanceOf(PiiGuardViolation.class)
        .hasMessage("payload field $.page exceeds 1024 bytes");
  }

  @Test
  void should_pass_binary_within_the_limit() {
    assertThatCode(() -> wideGuard.check(new Scan(new byte[16]))).doesNotThrowAnyException();
  }

  @Test
  void should_reject_a_node_it_cannot_inspect() {
    ObjectNode payload =
        jsonMapper.createObjectNode().putRawValue("blob", new RawValue("{\"rawText\":1}"));

    assertThatThrownBy(() -> wideGuard.check(payload))
        .isInstanceOf(PiiGuardViolation.class)
        .hasMessage("payload field $.blob cannot be inspected");
  }

  @Test
  void should_keep_default_denied_fields_when_extra_ones_are_configured() {
    assertThatThrownBy(() -> wideGuard.check(Map.of("iban", 1)))
        .isInstanceOf(PiiGuardViolation.class)
        .hasMessage("payload field $.iban is not allowed");
    assertThatThrownBy(() -> wideGuard.check(Map.of("rawText", 1)))
        .isInstanceOf(PiiGuardViolation.class)
        .hasMessage("payload field $.rawText is not allowed");
  }

  record Scan(byte[] page) {}

  record Placed(String documentId, Document document, List<String> tags) {}

  record Document(String type, int pages) {}
}
