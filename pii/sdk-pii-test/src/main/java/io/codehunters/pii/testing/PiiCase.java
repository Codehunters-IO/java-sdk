package io.codehunters.pii.testing;

import java.util.List;

/**
 * One masking check: {@code subject.toString()} must expose none of {@code secrets} and must carry
 * every {@code expectedFragments}. {@link #toString()} names the subject's class only, so a test
 * report never renders the secrets.
 *
 * @param subject the value-holding instance under test
 * @param secrets planted values that must not appear in the rendering
 * @param expectedFragments text that must appear in the rendering
 */
public record PiiCase(Object subject, List<String> secrets, List<String> expectedFragments) {

  /** Copies both lists so the case cannot change after it is registered. */
  public PiiCase {
    secrets = List.copyOf(secrets);
    expectedFragments = List.copyOf(expectedFragments);
  }

  @Override
  public String toString() {
    return "PiiCase(" + subject.getClass().getSimpleName() + ")";
  }
}
