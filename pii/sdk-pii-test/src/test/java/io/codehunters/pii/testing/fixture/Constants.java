package io.codehunters.pii.testing.fixture;

/** Static fields only, plus an anonymous class with a field: both skipped. */
public final class Constants {

  public static final String PREFIX = "fixture";

  private Constants() {}

  /** Returns an anonymous class instance, which the scanner must skip despite its field. */
  public static Object anonymous() {
    return new Object() {
      private final String label = PREFIX;

      @Override
      public String toString() {
        return label;
      }
    };
  }
}
