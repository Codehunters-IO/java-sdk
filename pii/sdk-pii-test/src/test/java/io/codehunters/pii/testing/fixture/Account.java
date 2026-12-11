package io.codehunters.pii.testing.fixture;

/** A class with an instance field: a value holder. */
public final class Account {

  private final String iban;

  public Account(String iban) {
    this.iban = iban;
  }

  public String iban() {
    return iban;
  }
}
