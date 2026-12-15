package io.codehunters.pii.testing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.micrometer.tracing.exporter.FinishedSpan;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.opentest4j.AssertionFailedError;

class SpanCaptureTest {

  private static final String CLEAN = "pii-name-00000000-fake-0000-0000-00000000000c";
  private static final String LEAKED = "pii-iban-00000000-fake-0000-0000-00000000000d";
  private static final List<String> MARKERS = List.of(CLEAN, LEAKED);

  private final SpanCapture capture = new SpanCapture();
  private SdkTracerProvider provider;
  private Tracer tracer;

  @BeforeEach
  void startProvider() {
    provider =
        SdkTracerProvider.builder()
            .addSpanProcessor(SimpleSpanProcessor.create(capture.exporter()))
            .build();
    tracer = provider.get("sdk-pii-test");
  }

  @AfterEach
  void stopProvider() {
    provider.shutdown();
  }

  @Test
  void should_fail_when_marker_survives_in_an_exported_span_attribute() {
    capture.arm();

    tracer.spanBuilder("extract").setAttribute("document.holder", LEAKED).startSpan().end();
    capture.flush(provider);

    assertLeakReported();
  }

  @Test
  void should_fail_when_marker_survives_in_a_span_event_attribute() {
    capture.arm();

    var span = tracer.spanBuilder("extract").startSpan();
    span.addEvent("parsed", Attributes.builder().put("field", LEAKED).build());
    span.end();
    capture.flush(provider);

    assertLeakReported();
  }

  @Test
  void should_fail_when_marker_survives_in_a_span_status_description() {
    capture.arm();

    tracer.spanBuilder("extract").startSpan().setStatus(StatusCode.ERROR, LEAKED).end();
    capture.flush(provider);

    assertLeakReported();
  }

  @Test
  void should_pass_when_exported_spans_carry_no_marker() {
    capture.arm();

    tracer.spanBuilder("extract").setAttribute("document.holder", "<masked>").startSpan().end();
    capture.flush(provider);

    capture.assertNoneContain(MARKERS);
    assertThat(capture.exported()).hasSize(1);
  }

  @Test
  void should_report_raw_attribute_keys_seen_before_filtering() {
    var span = mock(FinishedSpan.class);
    when(span.getTags()).thenReturn(Map.of("document.holder", LEAKED, "http.method", "POST"));
    capture.arm();

    var exportable = capture.inventory().isExportable(span);

    assertThat(exportable).isTrue();
    assertThat(capture.rawKeys()).containsExactly("document.holder", "http.method");
  }

  @Test
  void should_record_nothing_when_not_armed() {
    var span = mock(FinishedSpan.class);
    when(span.getTags()).thenReturn(Map.of("document.holder", LEAKED));

    capture.inventory().isExportable(span);
    tracer.spanBuilder("extract").setAttribute("document.holder", LEAKED).startSpan().end();

    assertThat(capture.rawKeys()).isEmpty();
    assertThat(capture.exported()).isEmpty();
  }

  @Test
  void should_stop_recording_when_disarmed() {
    capture.arm();
    capture.disarm();

    tracer.spanBuilder("extract").setAttribute("document.holder", LEAKED).startSpan().end();

    var error =
        catchThrowableOfType(AssertionFailedError.class, () -> capture.assertNoneContain(MARKERS));
    assertThat(error.getMessage()).isEqualTo("span channel exported no span");
  }

  private void assertLeakReported() {
    var error =
        catchThrowableOfType(AssertionFailedError.class, () -> capture.assertNoneContain(MARKERS));

    assertThat(error.getMessage()).isEqualTo("span channel leaks marker #1");
    assertThat(error.getMessage()).doesNotContain(LEAKED);
  }
}
