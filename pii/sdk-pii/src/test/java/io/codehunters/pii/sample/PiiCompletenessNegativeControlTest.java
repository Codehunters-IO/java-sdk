package io.codehunters.pii.sample;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.codehunters.pii.sample.document.SampleDocumentValue;
import io.codehunters.pii.sample.leaky.LeakingDocumentValue;
import io.codehunters.pii.testing.PiiAssertions;
import io.codehunters.pii.testing.PiiCompleteness;
import io.codehunters.pii.testing.PlantedValues;
import io.codehunters.pii.testing.ValueHolderScanner;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.opentest4j.AssertionFailedError;

/**
 * D-17 negative control: the completeness gate must fail when a document value is planted, or a
 * green run proves nothing. Each check is shown failing on the planted mistake and passing on the
 * sample's real value type. No containers.
 */
class PiiCompletenessNegativeControlTest {

  private static final String DOCUMENT_PACKAGE = "io.codehunters.pii.sample.document";
  private static final String LEAKY_PACKAGE = "io.codehunters.pii.sample.leaky";
  private static final Set<Class<?>> REGISTERED = Set.of(SampleDocumentValue.class);

  // The sample lives in test sources, so the scan must include test classes.
  private final ValueHolderScanner scanner = ValueHolderScanner.including();
  private final String secret = PlantedValues.marker("document");

  @Test
  void should_fail_the_leak_check_when_a_value_type_renders_its_text() {
    var leaking = new LeakingDocumentValue(secret);

    assertThrows(
        AssertionFailedError.class,
        () ->
            PiiAssertions.assertNoValueLeak(
                leaking, List.of(secret), List.of("LeakingDocumentValue")));
  }

  @Test
  void should_pass_the_leak_check_when_the_value_type_masks_its_text() {
    var masked = new SampleDocumentValue(secret);

    assertDoesNotThrow(
        () ->
            PiiAssertions.assertNoValueLeak(
                masked, List.of(secret), List.of("SampleDocumentValue[length=")));
  }

  @Test
  void should_fail_the_completeness_check_when_a_value_holder_is_not_registered() {
    assertThrows(
        AssertionFailedError.class,
        () -> PiiCompleteness.assertEveryValueHolderHasCase(scanner, REGISTERED, LEAKY_PACKAGE));
  }

  @Test
  void should_fail_the_completeness_check_when_a_planted_holder_sits_beside_registered_ones() {
    assertThrows(
        AssertionFailedError.class,
        () ->
            PiiCompleteness.assertEveryValueHolderHasCase(
                scanner, REGISTERED, DOCUMENT_PACKAGE, LEAKY_PACKAGE));
  }

  @Test
  void should_pass_the_completeness_check_when_every_value_holder_is_registered() {
    assertDoesNotThrow(
        () -> PiiCompleteness.assertEveryValueHolderHasCase(scanner, REGISTERED, DOCUMENT_PACKAGE));
  }
}
