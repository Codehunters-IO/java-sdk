package io.codehunters.pii.testing;

import io.micrometer.tracing.exporter.FinishedSpan;
import io.micrometer.tracing.exporter.SpanExportingPredicate;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.sdk.common.CompletableResultCode;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.EventData;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.export.SpanExporter;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;
import org.opentest4j.AssertionFailedError;

/**
 * Captures spans on the real export path. Register {@link #exporter()} with the tracer provider (in
 * Spring Boot, as a {@code SpanExporter} bean): it receives exactly what OTLP would, after every
 * span filter. {@link #inventory()} (a Micrometer {@code SpanExportingPredicate} bean) runs before
 * the filters and records attribute KEYS only. Both record nothing until {@link #arm()}, so tests
 * sharing a context pay no memory for them.
 */
public final class SpanCapture {

  private static final long FLUSH_SECONDS = 10;

  private final AtomicBoolean armed = new AtomicBoolean(false);
  private final List<SpanData> spans = new CopyOnWriteArrayList<>();
  private final Set<String> keys = ConcurrentHashMap.newKeySet();
  private final SpanExporter exporter = new RecordingExporter();

  /** Creates a disarmed capture. */
  public SpanCapture() {
    // Nothing is recorded until arm().
  }

  /**
   * Returns the exporter to register with the tracer provider.
   *
   * @return the recording exporter
   */
  public SpanExporter exporter() {
    return exporter;
  }

  /**
   * Returns a predicate that records raw attribute keys and exports every span. Needs {@code
   * io.micrometer:micrometer-tracing}.
   *
   * @return the raw key inventory
   */
  public SpanExportingPredicate inventory() {
    return this::inventoried;
  }

  /** Clears what was recorded and starts recording. */
  public void arm() {
    spans.clear();
    keys.clear();
    armed.set(true);
  }

  /** Stops recording; what was recorded stays. */
  public void disarm() {
    armed.set(false);
  }

  /**
   * Pushes every ended span through the span processors and the exporters now.
   *
   * @param provider the tracer provider {@link #exporter()} is registered with
   */
  public void flush(SdkTracerProvider provider) {
    provider.forceFlush().join(FLUSH_SECONDS, TimeUnit.SECONDS);
  }

  /**
   * Returns the spans exported since {@link #arm()}.
   *
   * @return the exported spans
   */
  public List<SpanData> exported() {
    return List.copyOf(spans);
  }

  /**
   * Returns the attribute keys seen before filtering since {@link #arm()}, sorted.
   *
   * @return the raw keys
   */
  public SortedSet<String> rawKeys() {
    return Collections.unmodifiableSortedSet(new TreeSet<>(keys));
  }

  /**
   * Fails with {@code span channel leaks marker #<i>} when a marker appears in an exported span's
   * name, attribute values, event names or attributes, or status description, and when no span was
   * exported at all.
   *
   * @param markers planted values; none may be empty
   */
  public void assertNoneContain(List<String> markers) {
    Leaks.requireMarkers(markers);
    var exported = exported();
    if (exported.isEmpty()) {
      throw new AssertionFailedError("span channel exported no span");
    }
    int leaked =
        Leaks.firstLeaked(markers, exported.stream().flatMap(SpanCapture::textsOf).toList());
    if (leaked >= 0) {
      throw new AssertionFailedError("span channel leaks marker #" + leaked);
    }
  }

  private boolean inventoried(FinishedSpan span) {
    if (armed.get()) {
      keys.addAll(span.getTags().keySet());
    }
    return true;
  }

  private static Stream<String> textsOf(SpanData span) {
    return Stream.of(
            Stream.of(span.getName(), span.getStatus().getDescription()),
            values(span.getAttributes()),
            span.getEvents().stream().flatMap(SpanCapture::textsOf))
        .flatMap(texts -> texts);
  }

  private static Stream<String> textsOf(EventData event) {
    return Stream.concat(Stream.of(event.getName()), values(event.getAttributes()));
  }

  private static Stream<String> values(Attributes attributes) {
    return attributes.asMap().values().stream().map(String::valueOf);
  }

  private final class RecordingExporter implements SpanExporter {

    @Override
    public CompletableResultCode export(Collection<SpanData> batch) {
      if (armed.get()) {
        spans.addAll(batch);
      }
      return CompletableResultCode.ofSuccess();
    }

    @Override
    public CompletableResultCode flush() {
      return CompletableResultCode.ofSuccess();
    }

    @Override
    public CompletableResultCode shutdown() {
      return CompletableResultCode.ofSuccess();
    }
  }
}
