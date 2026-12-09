package io.codehunters.pii.testing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

class PlantedValuesTest {

  private static final String MARKER_PATTERN =
      "pii-iban-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

  @Test
  void should_create_unique_marker_with_kind_when_planted_value_is_requested() {
    var first = PlantedValues.marker("iban");
    var second = PlantedValues.marker("iban");

    assertThat(first).matches(MARKER_PATTERN);
    assertThat(second).matches(MARKER_PATTERN);
    assertThat(first).isNotEqualTo(second);
  }

  @Test
  void should_reject_kind_when_it_is_not_a_lowercase_word() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> PlantedValues.marker("Bad Kind"))
        .withMessage("kind must match [a-z][a-z0-9-]*");
  }
}
