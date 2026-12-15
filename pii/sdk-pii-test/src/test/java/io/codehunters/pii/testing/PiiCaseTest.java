package io.codehunters.pii.testing;

import static org.assertj.core.api.Assertions.assertThat;

import io.codehunters.pii.testing.fixture.Customer;
import java.util.List;
import org.junit.jupiter.api.Test;

class PiiCaseTest {

  private static final String SECRET = "pii-name-00000000-fake-0000-0000-000000000003";

  @Test
  void should_render_subject_class_name_only_when_pii_case_to_string_is_called() {
    var pii = new PiiCase(new Customer(SECRET), List.of(SECRET), List.of("Customer"));

    var rendered = pii.toString();

    assertThat(rendered).isEqualTo("PiiCase(Customer)");
    assertThat(rendered).doesNotContain(SECRET);
  }

  @Test
  void should_keep_copies_of_the_lists_when_created() {
    var pii = new PiiCase(new Customer(SECRET), List.of(SECRET), List.of("Customer"));

    assertThat(pii.secrets()).containsExactly(SECRET);
    assertThat(pii.expectedFragments()).containsExactly("Customer");
  }
}
