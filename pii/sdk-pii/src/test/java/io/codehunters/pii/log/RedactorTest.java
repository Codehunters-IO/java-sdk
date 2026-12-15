package io.codehunters.pii.log;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import org.junit.jupiter.api.Test;

class RedactorTest {

  private static final String MASK = "[REDACTED]";

  private final Redactor redactor = Redactor.defaults();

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
}
