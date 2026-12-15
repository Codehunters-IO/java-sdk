package io.codehunters.pii.span;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ErrorTypesTest {

  @Test
  void should_report_absent_when_class_is_not_on_the_classpath() {
    assertThat(ErrorTypes.isPresent("io.codehunters.pii.span.DoesNotExist")).isFalse();
  }

  @Test
  void should_use_the_simple_class_name_when_error_is_not_from_the_bridge() {
    assertThat(ErrorTypes.typeOf(new IllegalStateException("pii-error-1")))
        .isEqualTo("IllegalStateException");
  }
}
