package io.codehunters.pii.span;

/**
 * Names the type of a recorded error. The OpenTelemetry bridge hands back its own {@code
 * AssertingThrowable} built from the exception event, so the real type is read from the {@code
 * exception.type} attribute. The bridge is optional: its classes are only touched when present.
 */
final class ErrorTypes {

  private static final boolean OTEL_BRIDGE_PRESENT =
      isPresent("io.micrometer.tracing.otel.bridge.OtelFinishedSpan");

  private ErrorTypes() {}

  static String typeOf(Throwable error) {
    String otelType = OTEL_BRIDGE_PRESENT ? OtelErrorType.typeOf(error) : null;
    return otelType != null ? otelType : error.getClass().getSimpleName();
  }

  static boolean isPresent(String className) {
    try {
      Class.forName(className, false, ErrorTypes.class.getClassLoader());
      return true;
    } catch (ClassNotFoundException | LinkageError absent) {
      return false;
    }
  }
}
