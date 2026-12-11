package io.codehunters.pii.span;

import io.micrometer.tracing.otel.bridge.OtelFinishedSpan;
import io.opentelemetry.api.common.AttributeKey;

/**
 * Reads {@code exception.type} from the OTel bridge's error. Loaded only when the bridge exists.
 */
final class OtelErrorType {

  private static final AttributeKey<String> EXCEPTION_TYPE =
      AttributeKey.stringKey("exception.type");

  private OtelErrorType() {}

  /**
   * @return the simple type name, or {@code null} when the error is not the bridge's or carries no
   *     type
   */
  static String typeOf(Throwable error) {
    if (!(error instanceof OtelFinishedSpan.AssertingThrowable asserting)) {
      return null;
    }
    String type = asserting.attributes.get(EXCEPTION_TYPE);
    return type == null ? null : type.substring(type.lastIndexOf('.') + 1);
  }
}
