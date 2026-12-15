package io.codehunters.pii.testing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import io.codehunters.pii.testing.fixture.Account;
import io.codehunters.pii.testing.fixture.Customer;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.opentest4j.AssertionFailedError;

class PiiCompletenessTest {

  private static final String FIXTURES = "io.codehunters.pii.testing.fixture";

  private final ValueHolderScanner scanner = ValueHolderScanner.including();

  @Test
  void should_fail_listing_missing_class_names_when_a_value_holder_has_no_case() {
    var error =
        catchThrowableOfType(
            AssertionFailedError.class,
            () -> PiiCompleteness.assertEveryValueHolderHasCase(scanner, Set.of(), FIXTURES));

    assertThat(error.getMessage()).isEqualTo("Missing PII cases for: [Account, Customer]");
  }

  @Test
  void should_name_only_the_uncovered_class_when_some_cases_are_registered() {
    var error =
        catchThrowableOfType(
            AssertionFailedError.class,
            () ->
                PiiCompleteness.assertEveryValueHolderHasCase(
                    scanner, Set.of(Customer.class), FIXTURES));

    assertThat(error.getMessage()).isEqualTo("Missing PII cases for: [Account]");
  }

  @Test
  void should_pass_when_every_value_holder_has_a_case() {
    PiiCompleteness.assertEveryValueHolderHasCase(
        scanner, Set.of(Customer.class, Account.class), FIXTURES);
  }
}
