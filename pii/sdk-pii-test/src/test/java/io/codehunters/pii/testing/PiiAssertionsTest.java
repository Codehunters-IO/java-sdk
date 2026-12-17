package io.codehunters.pii.testing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.opentest4j.AssertionFailedError;

class PiiAssertionsTest {

  private static final String SECRET = "pii-name-00000000-fake-0000-0000-000000000001";
  private static final String OTHER_SECRET = "pii-iban-00000000-fake-0000-0000-000000000002";

  private record Masked(String name) {
    @Override
    public String toString() {
      return "Masked[name=***]";
    }
  }

  private record Leaky(String name) {}

  @Test
  void should_pass_when_rendering_contains_fragments_and_no_secret() {
    var subject = new Masked(SECRET);

    PiiAssertions.assertNoValueLeak(subject, List.of(SECRET), List.of("Masked", "***"));
  }

  @Test
  void should_fail_naming_the_index_only_when_a_secret_leaks() {
    var subject = new Leaky(OTHER_SECRET);

    var error =
        catchThrowableOfType(
            AssertionFailedError.class,
            () ->
                PiiAssertions.assertNoValueLeak(
                    subject, List.of(SECRET, OTHER_SECRET), List.of("Leaky")));

    assertThat(error.getMessage()).isEqualTo("toString() leaks secret #1");
    assertThat(error.getMessage()).doesNotContain(OTHER_SECRET);
  }

  @Test
  void should_fail_when_an_expected_fragment_is_missing() {
    var subject = new Masked(SECRET);

    var error =
        catchThrowableOfType(
            AssertionFailedError.class,
            () ->
                PiiAssertions.assertNoValueLeak(
                    subject, List.of(SECRET), List.of("Masked", "name=<redacted>")));

    assertThat(error.getMessage()).isEqualTo("toString() misses fragment #1");
    assertThat(error.getMessage()).doesNotContain(SECRET);
  }

  @Test
  void should_reject_empty_secret_or_empty_fragments_when_arguments_are_invalid() {
    var subject = new Masked(SECRET);

    assertThatIllegalArgumentException()
        .isThrownBy(() -> PiiAssertions.assertNoValueLeak(subject, List.of(""), List.of("M")))
        .withMessage("secrets must not contain empty strings");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> PiiAssertions.assertNoValueLeak(subject, List.of(SECRET), List.of()))
        .withMessage("expectedFragments must not be empty");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> PiiAssertions.assertNoValueLeak(subject, List.of(SECRET), List.of("")))
        .withMessage("expectedFragments must not contain empty strings");
  }

  @Test
  void should_reject_empty_secrets_when_asserting_no_value_leak() {
    var subject = new Leaky(OTHER_SECRET);

    assertThatIllegalArgumentException()
        .isThrownBy(() -> PiiAssertions.assertNoValueLeak(subject, List.of(), List.of("Leaky")))
        .withMessage("secrets must not be empty");
  }
}
