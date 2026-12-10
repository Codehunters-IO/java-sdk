package io.codehunters.pii.config;

import io.codehunters.pii.span.PiiScrubbingSpanFilter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers each scrubbing piece when its stack is on the classpath. {@code
 * codehunters.pii.enabled=false} turns all of them off.
 */
@AutoConfiguration
@ConditionalOnBooleanProperty(name = "codehunters.pii.enabled", matchIfMissing = true)
@EnableConfigurationProperties(PiiProperties.class)
public class PiiAutoConfiguration {

  /** Creates the auto-configuration. Instantiated by the Spring container. */
  public PiiAutoConfiguration() {}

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
