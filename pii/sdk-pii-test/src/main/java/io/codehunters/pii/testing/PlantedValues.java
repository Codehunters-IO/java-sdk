package io.codehunters.pii.testing;

import java.util.UUID;
import java.util.regex.Pattern;

/** Unique, recognisable marker values to plant in a test and search for on every channel. */
public final class PlantedValues {

  private static final Pattern KIND = Pattern.compile("[a-z][a-z0-9-]*");

  private PlantedValues() {}

  /**
   * Returns {@code pii-<kind>-<random UUID>}: unique per call, obviously synthetic.
   *
   * @param kind what the marker stands for, e.g. {@code iban}; lower case
   * @return a fresh marker
   */
  public static String marker(String kind) {
    if (!KIND.matcher(kind).matches()) {
      throw new IllegalArgumentException("kind must match " + KIND.pattern());
    }
    return "pii-" + kind + "-" + UUID.randomUUID();
  }
}
