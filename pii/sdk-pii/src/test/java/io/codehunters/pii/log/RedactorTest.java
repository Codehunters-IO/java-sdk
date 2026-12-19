package io.codehunters.pii.log;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class RedactorTest {

  private static final String MASK = "[REDACTED]";

  private static final long MAX_MILLIS = 200;

  private final Redactor redactor = Redactor.defaults();

  static Stream<Arguments> emailsFollowedByPunctuation() {
    return Stream.of(
        Arguments.of("mail a@b.com.", "mail " + MASK + "."),
        Arguments.of("mail john.doe@acme.example.", "mail " + MASK + "."),
        Arguments.of("a@b.com,", MASK + ","),
        Arguments.of("(a@b.com)", "(" + MASK + ")"),
        Arguments.of("<a@b.com>", "<" + MASK + ">"));
  }

  static Stream<String> pathologicalInputs() {
    return Stream.of(
        "a".repeat(100_000),
        "A".repeat(100_000),
        "A1".repeat(50_000),
        "a.".repeat(50_000),
        "1-".repeat(50_000),
        "a@".repeat(50_000));
  }

  @Test
  void should_mask_long_digit_runs_emails_iban_like_and_mrz_lines_when_redacting() {
    String text =
        "card 4111 1111 1111 1111, account 0000-1111-2222, mail jane.doe@example.test,"
            + " iban XX00TEST0000000000000, mrz P<XXXDOE<<JANE<<<<<<<<<<<<<<<<<<<<<<<<<<";

    String redacted = redactor.redact(text);

    assertThat(redacted)
        .doesNotContain("4111", "0000-1111", "jane.doe", "example.test", "XX00TEST", "DOE<<JANE")
        .isEqualTo(
            "card "
                + MASK
                + ", account "
                + MASK
                + ", mail "
                + MASK
                + ", iban "
                + MASK
                + ", mrz "
                + MASK);
  }

  @Test
  void should_mask_an_email_with_a_sub_domain_when_redacting() {
    assertThat(redactor.redact("to a.b+c@mail.example.test now")).isEqualTo("to " + MASK + " now");
  }

  @Test
  void should_leave_short_ordinary_text_unchanged_when_redacting() {
    String text = "Order 1234567 processed for tenant acme in 42 ms";

    assertThat(redactor.redact(text)).isEqualTo(text);
  }

  @Test
  void should_apply_extra_patterns_when_configured() {
    Redactor extended = redactor.withExtra(List.of("CASE-[0-9]{3}"));

    assertThat(extended.redact("opened CASE-123 for jane@example.test"))
        .isEqualTo("opened " + MASK + " for " + MASK);
    assertThat(redactor.redact("opened CASE-123")).isEqualTo("opened CASE-123");
  }

  @Test
  void should_apply_only_given_rules_when_built_from_patterns() {
    Redactor custom = new Redactor(List.of(Pattern.compile("secret")));

    assertThat(custom.redact("a secret and jane@example.test"))
        .isEqualTo("a " + MASK + " and jane@example.test");
  }

  @Test
  void should_fail_fast_when_an_extra_pattern_is_invalid() {
    assertThatThrownBy(() -> redactor.withExtra(List.of("[unclosed")))
        .isInstanceOf(PatternSyntaxException.class);
  }

  @ParameterizedTest
  @MethodSource("emailsFollowedByPunctuation")
  void should_mask_an_email_when_followed_by_punctuation(String text, String expected) {
    assertThat(redactor.redact(text)).isEqualTo(expected);
  }

  @ParameterizedTest
  @ValueSource(ints = {64, 100})
  void should_mask_an_email_with_a_100_character_local_part(int localPartLength) {
    assertThat(redactor.redact("x".repeat(localPartLength) + "@b.com")).isEqualTo(MASK);
  }

  @ParameterizedTest
  @MethodSource("pathologicalInputs")
  void should_redact_pathological_input_within_200_ms(String text) {
    redactor.redact("warm up a@b.com 4111 1111 1111 1111");

    long started = System.nanoTime();
    redactor.redact(text);
    long elapsedMillis = (System.nanoTime() - started) / 1_000_000;

    assertThat(elapsedMillis).isLessThan(MAX_MILLIS);
  }

  @Test
  void should_leave_a_long_run_of_lower_case_letters_unchanged() {
    String text = "a".repeat(100_000);

    assertThat(redactor.redact(text)).isEqualTo(text);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "id 123e4567-e89b-12d3-a456-426614174000",
        "id 123E4567-E89B-12D3-A456-426614174000",
        "on 2026-12-16",
        "at 2026-12-16T10:15:00Z"
      })
  void should_keep_uuids_and_iso_dates_when_redacting(String text) {
    assertThat(redactor.redact(text)).isEqualTo(text);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {"card 4111 1111 1111 1111", "card 4111-1111-1111-1111", "acct 123456789012"})
  void should_still_mask_card_numbers_when_dates_are_kept(String text) {
    assertThat(redactor.redact(text)).isEqualTo(text.substring(0, 5) + MASK);
  }
}
