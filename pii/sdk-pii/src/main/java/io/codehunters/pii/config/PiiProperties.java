package io.codehunters.pii.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuration for the PII scrubbing SDK, bound from the {@code codehunters.pii} prefix.
 *
 * @param enabled whether any scrubbing bean is registered
 * @param span the span channel
 * @param log the log channel
 * @param event the outbox event channel
 */
@ConfigurationProperties(prefix = "codehunters.pii")
public record PiiProperties(
    @DefaultValue("true") boolean enabled,
    @DefaultValue Span span,
    @DefaultValue Log log,
    @DefaultValue Event event) {

  /**
   * The span channel.
   *
   * @param allowedKeys tag keys the service has reviewed and exports on top of the generic
   *     allowlist, matched exactly
   */
  public record Span(@DefaultValue List<String> allowedKeys) {

    /** Freezes the key list. */
    public Span {
      allowedKeys = List.copyOf(allowedKeys);
    }
  }

  /**
   * The log channel.
   *
   * @param extraPatterns regular expressions masked in log values on top of the default rules
   */
  public record Log(@DefaultValue List<String> extraPatterns) {

    /** Freezes the pattern list. */
    public Log {
      extraPatterns = List.copyOf(extraPatterns);
    }
  }

  /**
   * The outbox event channel.
   *
   * @param deniedFields JSON field names a payload must never carry, at any depth; names added to
   *     {@code EventPayloadGuard.DEFAULT_DENIED_FIELDS}; matched ignoring case, {@code _} and
   *     {@code -}
   * @param maxStringLength the longest string value a payload may carry
   */
  public record Event(
      @DefaultValue({"value", "rawText", "text", "content", "ocrText"}) List<String> deniedFields,
      @DefaultValue("1024") int maxStringLength) {

    /** Freezes the field list and rejects a non-positive length. */
    public Event {
      deniedFields = List.copyOf(deniedFields);
      if (maxStringLength <= 0) {
        throw new IllegalArgumentException(
            "codehunters.pii.event.max-string-length must be > 0, got " + maxStringLength);
      }
    }
  }
}
