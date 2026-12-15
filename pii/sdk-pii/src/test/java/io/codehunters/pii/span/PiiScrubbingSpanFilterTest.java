package io.codehunters.pii.span;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.micrometer.tracing.exporter.FinishedSpan;
import io.micrometer.tracing.otel.bridge.OtelFinishedSpan;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.sdk.trace.ReadableSpan;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.EventData;
import io.opentelemetry.sdk.trace.data.SpanData;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * Runs the filter on the real OpenTelemetry bridge: spans are built by the SDK, wrapped the way
 * Boot's exporter wraps them and read back as the {@link SpanData} the OTLP exporter would send.
 */
class PiiScrubbingSpanFilterTest {

  private static final String MARKER = "pii-span-0f3a9c1e";
  private static final String EXCEPTION_EVENT = "exception";
  private static final AttributeKey<String> EXCEPTION_MESSAGE =
      AttributeKey.stringKey("exception.message");
  private static final AttributeKey<String> EXCEPTION_STACKTRACE =
      AttributeKey.stringKey("exception.stacktrace");
  private static final AttributeKey<String> TEXT = AttributeKey.stringKey("text");

  private final PiiScrubbingSpanFilter filter = new PiiScrubbingSpanFilter(List.of());
  private final Tracer tracer = SdkTracerProvider.builder().build().get("pii-span-filter-test");

  @Test
  void should_keep_only_allowlisted_tags_when_span_has_arbitrary_tags() {
    Attributes tags =
        Attributes.builder()
            .put("uri", "/v1/documents")
            .put("uri.extra", MARKER)
            .put("http.url", "/v1/documents/" + MARKER)
            .put("prompt", MARKER)
            .put("messaging.system", "kafka")
            .put("messaging.message.id", MARKER)
            .build();

    SpanData exported = scrub(filter, finished(span -> span.setAllAttributes(tags)));

    assertThat(tagsOf(exported))
        .containsExactlyInAnyOrderEntriesOf(
            Map.of("uri", "/v1/documents", "messaging.system", "kafka"));
  }

  @Test
  void should_keep_every_generic_key_when_span_carries_them_all() {
    var builder = Attributes.builder();
    PiiScrubbingSpanFilter.DEFAULT_ALLOWED_KEYS.forEach(key -> builder.put(key, "v"));
    Attributes tags = builder.build();

    SpanData exported = scrub(filter, finished(span -> span.setAllAttributes(tags)));

    assertThat(tagsOf(exported).keySet())
        .containsExactlyInAnyOrderElementsOf(PiiScrubbingSpanFilter.DEFAULT_ALLOWED_KEYS);
  }

  @Test
  void should_keep_service_configured_keys_when_allowed_keys_are_set() {
    PiiScrubbingSpanFilter configured =
        new PiiScrubbingSpanFilter(List.of("provider", "document_type"));
    Attributes tags =
        Attributes.builder()
            .put("provider", "ollama")
            .put("document_type", "BANK_STATEMENT")
            .put("reason", MARKER)
            .build();

    SpanData exported = scrub(configured, finished(span -> span.setAllAttributes(tags)));

    assertThat(tagsOf(exported))
        .containsExactlyInAnyOrderEntriesOf(
            Map.of("provider", "ollama", "document_type", "BANK_STATEMENT"));
  }

  @Test
  void should_drop_exception_events_when_span_has_them() {
    SpanData exported =
        scrub(
            filter,
            finished(
                span ->
                    span.addEvent("ocr.page", Attributes.of(TEXT, MARKER))
                        .recordException(new IllegalStateException("leaked " + MARKER))));

    assertThat(exported.getEvents()).extracting(EventData::getName).contains("ocr.page");
    assertThat(exported.getEvents()).allSatisfy(event -> assertNoMarker(event.getAttributes()));
    assertThat(exported.getEvents().stream().filter(e -> e.getName().equals(EXCEPTION_EVENT)))
        .singleElement()
        .satisfies(event -> assertThat(event.getAttributes().get(EXCEPTION_STACKTRACE)).isNull());
  }

  @Test
  void should_keep_events_and_report_no_error_when_span_recorded_none() {
    FinishedSpan scrubbed = filter.map(finished(span -> span.addEvent("ocr.page")));

    assertThat(scrubbed.getError()).isNull();
    assertThat(OtelFinishedSpan.toOtel(scrubbed).getEvents())
        .extracting(EventData::getName)
        .containsExactly("ocr.page");
  }

  @Test
  void should_use_exception_type_attribute_when_error_is_an_otel_asserting_throwable() {
    SpanData exported =
        scrub(
            filter,
            finished(span -> span.recordException(new IllegalStateException("leaked " + MARKER))));

    EventData exception =
        exported.getEvents().stream()
            .filter(e -> e.getName().equals(EXCEPTION_EVENT))
            .findFirst()
            .orElseThrow();
    assertThat(exception.getAttributes().get(EXCEPTION_MESSAGE)).isEqualTo("IllegalStateException");
    assertNoMarker(exported.getAttributes());
  }

  @Test
  void should_replace_error_with_type_only_when_span_failed() {
    FinishedSpan span = mock(FinishedSpan.class);
    when(span.getTypedTags()).thenReturn(new HashMap<>(Map.of("uri", "/x", "text", MARKER)));
    when(span.getEvents()).thenReturn(List.of());
    when(span.getError())
        .thenReturn(new IllegalArgumentException(MARKER, new IllegalStateException(MARKER)));
    ArgumentCaptor<Throwable> error = ArgumentCaptor.forClass(Throwable.class);

    filter.map(span);

    verify(span).setError(error.capture());
    verify(span).setTypedTags(Map.of("uri", "/x"));
    Throwable replaced = error.getValue();
    assertThat(replaced.getMessage()).isEqualTo("IllegalArgumentException");
    assertThat(replaced).hasToString("IllegalArgumentException").hasNoCause();
    assertThat(replaced.getStackTrace()).isEmpty();
  }

  @Test
  void should_stay_free_of_the_error_message_when_span_is_scrubbed_twice() {
    FinishedSpan once =
        filter.map(finished(span -> span.recordException(new IllegalArgumentException(MARKER))));

    SpanData twice = OtelFinishedSpan.toOtel(filter.map(once));

    assertThat(twice.getEvents().stream().filter(e -> e.getName().equals(EXCEPTION_EVENT)))
        .hasSize(1)
        .allSatisfy(event -> assertNoMarker(event.getAttributes()));
  }

  @Test
  void should_leave_spans_without_tags_untouched_when_nothing_is_set() {
    FinishedSpan span = mock(FinishedSpan.class);
    when(span.getTypedTags()).thenReturn(Map.of());
    when(span.getEvents()).thenReturn(List.of());

    assertThat(filter.map(span)).isSameAs(span);
    verify(span).setTypedTags(Map.of());
    verify(span).setEvents(any());
  }

  private FinishedSpan finished(Consumer<Span> build) {
    Span span = tracer.spanBuilder("http post /v1/documents").startSpan();
    build.accept(span);
    span.end();
    return OtelFinishedSpan.fromOtel(((ReadableSpan) span).toSpanData());
  }

  private static SpanData scrub(PiiScrubbingSpanFilter filter, FinishedSpan span) {
    return OtelFinishedSpan.toOtel(filter.map(span));
  }

  private static Map<String, String> tagsOf(SpanData data) {
    Map<String, String> tags = new HashMap<>();
    data.getAttributes().forEach((key, value) -> tags.put(key.getKey(), String.valueOf(value)));
    return tags;
  }

  private static void assertNoMarker(Attributes attributes) {
    assertThat(attributes.asMap().values()).noneMatch(value -> value.toString().contains(MARKER));
  }
}
