package io.codehunters.security.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;

class NoStoreAutoConfigurationTest {

  private static final String REGISTRATION = "noStoreCacheControlFilterRegistration";

  private final FakeKeycloak keycloak = new FakeKeycloak();

  private final WebApplicationContextRunner runner =
      new WebApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(KeycloakSecurityAutoConfiguration.class))
          .withPropertyValues(
              "codehunters.security.url=" + keycloak.url(),
              "codehunters.security.allow-insecure-http=true",
              "codehunters.security.realm=" + FakeKeycloak.REALM,
              "codehunters.security.audiences[0]=" + FakeKeycloak.CLIENT_ID);

  @AfterEach
  void tearDown() {
    keycloak.close();
  }

  @Test
  void should_register_the_filter_when_the_application_declares_its_own_security_filter_chain() {
    runner
        .withUserConfiguration(ApplicationSecurity.class)
        .run(
            context -> {
              assertThat(context).doesNotHaveBean("keycloakSecurityFilterChain");
              assertThat(context).hasBean(REGISTRATION);
              assertThat(context.getBean(REGISTRATION, FilterRegistrationBean.class).getOrder())
                  .isEqualTo(Ordered.HIGHEST_PRECEDENCE);
            });
  }

  @Test
  void should_not_register_the_filter_when_cache_control_no_store_is_false() {
    runner
        .withPropertyValues("codehunters.security.cache-control.no-store=false")
        .run(
            context -> {
              assertThat(context).hasNotFailed();
              assertThat(context).doesNotHaveBean(REGISTRATION);
            });
  }

  @Configuration(proxyBeanMethods = false)
  @EnableWebSecurity
  static class ApplicationSecurity {
    @Bean
    SecurityFilterChain applicationFilterChain(HttpSecurity http) throws Exception {
      return http.build();
    }
  }
}
