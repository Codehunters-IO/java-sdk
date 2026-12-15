package io.codehunters.pii.config;

import io.codehunters.pii.event.EventPayloadGuard;
import io.codehunters.pii.log.Redactor;
import io.codehunters.pii.span.PiiScrubbingSpanFilter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

/**
 * Registers each scrubbing piece when its stack is on the classpath. {@code
 * codehunters.pii.enabled=false} turns all of them off. Runs after Boot's Jackson
 * auto-configuration so the application's {@link JsonMapper} is visible to the event guard.
 *
 * <p>The structured log customizer is not a bean: Boot loads it from {@code
 * META-INF/spring.factories} while logging starts.
 */
@AutoConfiguration(
    afterName = "org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration")
@ConditionalOnBooleanProperty(name = "codehunters.pii.enabled", matchIfMissing = true)
@EnableConfigurationProperties(PiiProperties.class)
public class PiiAutoConfiguration {

  /** Creates the auto-configuration. Instantiated by the Spring container. */
  public PiiAutoConfiguration() {}

  /**
   * Provides the redactor with the service's extra patterns, for code that masks text itself.
   *
   * @param properties the bound properties
   * @return the default rules plus {@code codehunters.pii.log.extra-patterns}
   */
  @Bean
  @ConditionalOnMissingBean
  public Redactor piiRedactor(PiiProperties properties) {
    return Redactor.defaults().withExtra(properties.log().extraPatterns());
  }

  /** The event channel; nested so the class condition is evaluated before Jackson is loaded. */
  @Configuration(proxyBeanMethods = false)
  @ConditionalOnClass(name = "tools.jackson.databind.json.JsonMapper")
  static class EventGuardConfiguration {

    /**
     * Provides the guard services call before {@code OutboxWriter.save}.
     *
     * @param jsonMapper the application's mapper, the one the outbox serializes with
     * @param properties the bound properties
     * @return the guard with the service's denied fields and length limit
     */
    @Bean
    @ConditionalOnBean(JsonMapper.class)
    @ConditionalOnMissingBean
    EventPayloadGuard eventPayloadGuard(JsonMapper jsonMapper, PiiProperties properties) {
      return new EventPayloadGuard(jsonMapper, properties.event());
    }
  }

  /** The span channel; nested so the class condition is evaluated before the filter is loaded. */
  @Configuration(proxyBeanMethods = false)
  @ConditionalOnClass(name = "io.micrometer.tracing.exporter.SpanFilter")
  static class SpanScrubbingConfiguration {

    /**
     * Provides the span filter Boot's tracing exporter applies before export.
     *
     * @param properties the bound properties
     * @return the default-deny filter with the service's extra keys
     */
    @Bean
    @ConditionalOnMissingBean
    PiiScrubbingSpanFilter piiScrubbingSpanFilter(PiiProperties properties) {
      return new PiiScrubbingSpanFilter(properties.span().allowedKeys());
    }
  }
}
