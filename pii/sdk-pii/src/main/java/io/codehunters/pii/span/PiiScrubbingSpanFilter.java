package io.codehunters.pii.span;

import io.micrometer.tracing.exporter.FinishedSpan;
import io.micrometer.tracing.exporter.SpanFilter;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Removes document values from every span before it is exported.
 *
 * <p>Default-deny: only allowlisted tag keys survive, so a key added later by any instrumentation
 * is dropped until someone reviews it. Keys match exactly, never by prefix, so a new {@code
 * messaging.*} key (a record key, a message id, a consumer group) is dropped like any other. The
 * allowlist is {@link #DEFAULT_ALLOWED_KEYS} plus the service's {@code
 * codehunters.pii.span.allowed-keys}.
 *
 * <p>Event names stay but their attributes go, and {@code exception} events are dropped. A recorded
 * error is replaced by one carrying only the original exception type: no message, no stack trace,
 * no cause. Name, trace id, span id, parent id and timestamps are untouched, so traces still join
 * up.
 *
 * <p>Limit: the span status description is outside the reach of a {@link SpanFilter}; the tracing
 * bridge fills it with the exception message, so exception messages must never carry document
 * values in the first place.
 */
public final class PiiScrubbingSpanFilter implements SpanFilter {

  /** Low-cardinality keys of HTTP and messaging observations that never carry document values. */
  public static final Set<String> DEFAULT_ALLOWED_KEYS =
      Set.of(
          "http.request.method",
          "method",
          "uri",
          "status",
          "exception",
          "error",
          "spring.kafka.listener.id",
          "messaging.system",
          "messaging.operation",
          "messaging.destination.name",
          "messaging.destination.kind",
          "messaging.source.name",
          "messaging.source.kind",
          "messaging.partition");

  private static final String EXCEPTION_EVENT = "exception";

  private final Set<String> allowedKeys;

  /**
   * Creates the filter.
   *
   * @param extraAllowedKeys keys the service has reviewed and allows on top of {@link
   *     #DEFAULT_ALLOWED_KEYS}, matched exactly
   */
  public PiiScrubbingSpanFilter(Collection<String> extraAllowedKeys) {
    Set<String> keys = new HashSet<>(DEFAULT_ALLOWED_KEYS);
    keys.addAll(extraAllowedKeys);
    this.allowedKeys = Set.copyOf(keys);
  }

  @Override
  public FinishedSpan map(FinishedSpan span) {
    Throwable error = span.getError();
    span.setTypedTags(scrubTags(span.getTypedTags()));
    span.setEvents(scrubEvents(span.getEvents()));
    if (error != null) {
      span.setError(new ScrubbedException(ErrorTypes.typeOf(error)));
    }
    return span;
  }

  private Map<String, Object> scrubTags(Map<String, Object> tags) {
    Map<String, Object> kept = new LinkedHashMap<>();
    tags.forEach(
        (key, value) -> {
          if (allowedKeys.contains(key)) {
            kept.put(key, value);
          }
        });
    return kept;
  }

  /**
   * The OTel bridge rebuilds events from (time, name) only, so re-setting them drops attributes.
   */
  private static List<Map.Entry<Long, String>> scrubEvents(
      Collection<Map.Entry<Long, String>> events) {
    return events.stream().filter(event -> !EXCEPTION_EVENT.equals(event.getValue())).toList();
  }

  /**
   * Stands in for the recorded error. The bridge exports {@code toString()} as {@code
   * exception.message}, so it returns the original type name; no stack trace, no cause.
   */
  private static final class ScrubbedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String type;

    private ScrubbedException(String type) {
      super(type, null, false, false);
      this.type = type;
    }

    @Override
    public String toString() {
      return type;
    }
  }
}
