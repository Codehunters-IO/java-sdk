package io.codehunters.pii.testing.fixture;

/** Shaped like a Kotlin {@code object}: a static {@code INSTANCE} field. Skipped. */
public final class Singleton {

  public static final Singleton INSTANCE = new Singleton();

  private final String state = "single";

  private Singleton() {}

  public String state() {
    return state;
  }
}
