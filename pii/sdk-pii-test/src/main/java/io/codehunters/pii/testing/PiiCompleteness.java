package io.codehunters.pii.testing;

import java.util.Set;
import org.opentest4j.AssertionFailedError;

/**
 * The completeness half of the {@code toString()} gate: no value-holding type can be added without
 * a {@link PiiCase} for it.
 */
public final class PiiCompleteness {

  private PiiCompleteness() {}

  /**
   * Fails when a value holder found by {@code scanner} in {@code packages} is not in {@code
   * registered}. The message lists the sorted simple class names; class names are not values.
   *
   * @param scanner selects the value-holding classes
   * @param registered the classes that have a {@link PiiCase}
   * @param packages packages to scan
   */
  public static void assertEveryValueHolderHasCase(
      ValueHolderScanner scanner, Set<Class<?>> registered, String... packages) {
    var missing =
        scanner.valueHolders(packages).stream()
            .filter(type -> !registered.contains(type))
            .map(Class::getSimpleName)
            .sorted()
            .toList();
    if (!missing.isEmpty()) {
      throw new AssertionFailedError("Missing PII cases for: " + missing);
    }
  }
}
