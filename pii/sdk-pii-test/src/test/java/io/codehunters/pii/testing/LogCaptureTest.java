package io.codehunters.pii.testing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.opentest4j.AssertionFailedError;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

class LogCaptureTest {

  private static final Logger LOG = LoggerFactory.getLogger(LogCaptureTest.class);
  private static final String CLEAN = "pii-name-00000000-fake-0000-0000-00000000000a";
  private static final String LEAKED = "pii-iban-00000000-fake-0000-0000-00000000000b";
  private static final List<String> MARKERS = List.of(CLEAN, LEAKED);
  private static final String LEAK_MESSAGE = "log channel leaks marker #1";

  private LogCapture capture;

  @BeforeEach
  void startCapture() {
    capture = LogCapture.start();
  }

  @AfterEach
  void stopCapture() {
    capture.close();
    MDC.clear();
  }

  @Test
  void should_fail_naming_index_when_a_marker_appears_in_formatted_message() {
    LOG.info("account {}", LEAKED);

    assertLeakReported();
  }

  @Test
  void should_fail_naming_index_when_a_marker_appears_in_raw_message() {
    LOG.info("account " + LEAKED);

    assertLeakReported();
  }

  @Test
  void should_fail_naming_index_when_a_marker_appears_in_raw_args() {
    LOG.info("account received", new StringBuilder(LEAKED));

    assertLeakReported();
  }

  @Test
  void should_fail_naming_index_when_a_marker_appears_in_mdc() {
    MDC.put("holder", LEAKED);
    LOG.info("account received");

    assertLeakReported();
  }

  @Test
  void should_fail_naming_index_when_a_marker_appears_in_key_value_pairs() {
    LOG.atInfo().addKeyValue("holder", LEAKED).log("account received");

    assertLeakReported();
  }

  @Test
  void should_fail_naming_index_when_a_marker_appears_in_throwable_chain() {
    var cause = new IllegalStateException("lookup failed for " + LEAKED);
    LOG.warn("account rejected", new IllegalArgumentException("rejected", cause));

    assertLeakReported();
  }

  @Test
  void should_pass_when_no_marker_was_logged() {
    LOG.info("account {} received", "<masked>");

    capture.assertNoneContain(MARKERS);
  }

  @Test
  void should_fail_when_no_event_was_captured() {
    var error =
        catchThrowableOfType(AssertionFailedError.class, () -> capture.assertNoneContain(MARKERS));

    assertThat(error.getMessage()).isEqualTo("log channel captured no event");
  }

  @Test
  void should_reject_empty_marker_when_arguments_are_invalid() {
    LOG.info("account received");

    assertThatIllegalArgumentException()
        .isThrownBy(() -> capture.assertNoneContain(List.of("")))
        .withMessage("markers must not contain empty strings");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> capture.assertNoneContain(List.of()))
        .withMessage("markers must not be empty");
  }

  @Test
  void should_detach_appender_when_closed() {
    capture.close();

    LOG.info("account {}", LEAKED);

    assertThat(capture.texts()).isEmpty();
  }

  private void assertLeakReported() {
    var error =
        catchThrowableOfType(AssertionFailedError.class, () -> capture.assertNoneContain(MARKERS));

    assertThat(error.getMessage()).isEqualTo(LEAK_MESSAGE);
    assertThat(error.getMessage()).doesNotContain(LEAKED);
  }
}
