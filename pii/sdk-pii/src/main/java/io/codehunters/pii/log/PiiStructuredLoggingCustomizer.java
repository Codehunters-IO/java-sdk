package io.codehunters.pii.log;

import java.util.List;
import java.util.Set;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.json.JsonWriter;
import org.springframework.boot.json.JsonWriter.MemberPath;
import org.springframework.boot.json.JsonWriter.ValueProcessor;
import org.springframework.boot.logging.structured.StructuredLoggingJsonMembersCustomizer;
import org.springframework.core.env.Environment;

/**
 * Masks string values in Spring Boot structured JSON logs ({@code logging.structured.format.*})
 * through a {@link Redactor}. Boot loads it from {@code META-INF/spring.factories} while logging
 * starts, before any bean exists, so it reads {@code codehunters.pii.enabled} and {@code
 * codehunters.pii.log.extra-patterns} straight from the {@link Environment}.
 *
 * <p>Timestamps and trace correlation ids are left alone: they are not document values, and masking
 * them would break log ordering and trace joins.
 */
public final class PiiStructuredLoggingCustomizer
    implements StructuredLoggingJsonMembersCustomizer<Object> {

  /** Structural members of Boot's formats whose values are never document values. */
  private static final Set<String> KEPT_PATHS =
      Set.of(
          "@timestamp",
          "timestamp",
          "@version",
          "traceId",
          "spanId",
          "trace.id",
          "span.id",
          "trace_id",
          "span_id",
          "ecs.version");

  private final boolean enabled;
  private final Redactor redactor;

  /**
   * Creates the customizer from the logging environment. Boot supplies the {@link Environment}.
   *
   * @param environment the application environment
   */
  public PiiStructuredLoggingCustomizer(Environment environment) {
    Binder binder = Binder.get(environment);
    this.enabled = binder.bind("codehunters.pii.enabled", Boolean.class).orElse(true);
    this.redactor =
        Redactor.defaults()
            .withExtra(
                binder
                    .bind("codehunters.pii.log.extra-patterns", Bindable.listOf(String.class))
                    .orElse(List.of()));
  }

  @Override
  public void customize(JsonWriter.Members<Object> members) {
    if (enabled) {
      members.applyingValueProcessor(
          ValueProcessor.of(String.class, redactor::redact)
              .whenHasPath(PiiStructuredLoggingCustomizer::isMasked));
    }
  }

  private static boolean isMasked(MemberPath path) {
    return !KEPT_PATHS.contains(path.toUnescapedString());
  }
}
