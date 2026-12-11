package io.codehunters.pii.event;

/**
 * Thrown when an outbox payload carries a denied field or an over-long string. The message names
 * the JSON path only, never the value, so the exception cannot copy document data into logs.
 */
public final class PiiGuardViolation extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /**
   * Creates the violation.
   *
   * @param message the path-only description
   */
  public PiiGuardViolation(String message) {
    super(message);
  }
}
