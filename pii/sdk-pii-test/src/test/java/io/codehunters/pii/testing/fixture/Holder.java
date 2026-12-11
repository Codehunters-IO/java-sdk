package io.codehunters.pii.testing.fixture;

/** Hosts a class named like a Kotlin companion, which the scanner must skip. */
public final class Holder {

  private Holder() {}

  /** Named like a Kotlin companion object: a generated class. */
  public static final class Companion {
    private final String generated = "companion";

    public String generated() {
      return generated;
    }
  }
}
