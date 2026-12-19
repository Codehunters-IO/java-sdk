package io.codehunters.pii.testing;

import java.util.List;
import org.opentest4j.AssertionFailedError;

/**
 * Asserts that a rendering exposes none of the planted secrets and still carries every expected
 * fragment. The positive half matters: an empty or constant {@code toString()} must not pass.
 */
public final class PiiAssertions {

  private PiiAssertions() {}

  /**
   * Fails when {@code subject.toString()} contains a secret or misses a fragment. The message names
   * the index of the offending entry only, never its text nor the rendering.
   *
   * @param subject the value-holding instance under test
   * @param secrets planted values that must not appear; at least one, none may be empty
   * @param expectedFragments text that must appear, such as the class name; at least one
   */
  public static void assertNoValueLeak(
      Object subject, List<String> secrets, List<String> expectedFragments) {
    requireArguments(secrets, expectedFragments);
    String rendered = subject.toString();
    failOnFirst(indexOfFirst(secrets, rendered, true), "toString() leaks secret #");
    failOnFirst(indexOfFirst(expectedFragments, rendered, false), "toString() misses fragment #");
  }

  private static void requireArguments(List<String> secrets, List<String> expectedFragments) {
    if (secrets.isEmpty()) {
      throw new IllegalArgumentException("secrets must not be empty");
    }
    if (secrets.stream().anyMatch(String::isEmpty)) {
      throw new IllegalArgumentException("secrets must not contain empty strings");
    }
    if (expectedFragments.isEmpty()) {
      throw new IllegalArgumentException("expectedFragments must not be empty");
    }
    if (expectedFragments.stream().anyMatch(String::isEmpty)) {
      throw new IllegalArgumentException("expectedFragments must not contain empty strings");
    }
  }

  private static int indexOfFirst(List<String> values, String rendered, boolean present) {
    for (int i = 0; i < values.size(); i++) {
      if (rendered.contains(values.get(i)) == present) {
        return i;
      }
    }
    return -1;
  }

  private static void failOnFirst(int index, String message) {
    if (index >= 0) {
      throw new AssertionFailedError(message + index);
    }
  }
}
