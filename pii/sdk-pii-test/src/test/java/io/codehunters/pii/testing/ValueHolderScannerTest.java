package io.codehunters.pii.testing;

import static org.assertj.core.api.Assertions.assertThat;

import io.codehunters.pii.testing.fixture.Account;
import io.codehunters.pii.testing.fixture.Constants;
import io.codehunters.pii.testing.fixture.Customer;
import io.codehunters.pii.testing.fixture.Holder;
import io.codehunters.pii.testing.fixture.Lookup;
import io.codehunters.pii.testing.fixture.Singleton;
import io.codehunters.pii.testing.fixture.Status;
import org.junit.jupiter.api.Test;

class ValueHolderScannerTest {

  private static final String FIXTURES = "io.codehunters.pii.testing.fixture";

  @Test
  void should_find_records_and_classes_with_instance_fields_when_scanning_fixture_package() {
    var holders = ValueHolderScanner.including().valueHolders(FIXTURES);

    assertThat(holders).containsExactlyInAnyOrder(Customer.class, Account.class);
  }

  @Test
  void
      should_skip_enums_interfaces_anonymous_synthetic_and_static_instance_holders_when_scanning() {
    var anonymous = Constants.anonymous().getClass();

    var holders = ValueHolderScanner.including().valueHolders(FIXTURES);

    assertThat(holders)
        .doesNotContain(
            Status.class,
            Lookup.class,
            Constants.class,
            anonymous,
            Holder.class,
            Holder.Companion.class,
            Singleton.class);
  }

  @Test
  void should_ignore_test_classes_when_scanning_production_classes_only() {
    var holders = ValueHolderScanner.productionClasses().valueHolders(FIXTURES);

    assertThat(holders).isEmpty();
  }
}
