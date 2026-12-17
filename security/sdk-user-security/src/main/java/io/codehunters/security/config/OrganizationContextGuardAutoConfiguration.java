package io.codehunters.security.config;

import io.codehunters.security.mvc.OrganizationContextBinderGuard;
import io.codehunters.security.mvc.OrganizationContextParameterGuard;
import io.codehunters.security.organization.OrganizationContextResolver;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Keeps {@link io.codehunters.security.organization.OrganizationContext} parameters from ever being
 * data-bound from the request. Deliberately not conditional on {@code
 * codehunters.security.enabled}: with security off, or in {@code @WebMvcTest} slices that do not
 * load {@link KeycloakSecurityAutoConfiguration}, such parameters must still fail closed.
 */
@AutoConfiguration(after = KeycloakSecurityAutoConfiguration.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnClass(WebMvcConfigurer.class)
public class OrganizationContextGuardAutoConfiguration {

  /** Creates the auto-configuration. Instantiated by the Spring container. */
  public OrganizationContextGuardAutoConfiguration() {}

  /**
   * Refuses data binders that target an organization context ({@code @ModelAttribute},
   * {@code @RequestBody}).
   *
   * @return the binder guard
   */
  @Bean
  public OrganizationContextBinderGuard organizationContextBinderGuard() {
    return new OrganizationContextBinderGuard();
  }

  /**
   * Registers {@link OrganizationContextParameterGuard} when no {@link OrganizationContextResolver}
   * exists; otherwise the Keycloak configuration registers the real resolver, which claims the same
   * parameters.
   *
   * @param organizations the resolver, when the security auto-configuration provides one
   * @return the configurer
   */
  @Bean
  public WebMvcConfigurer organizationContextParameterGuardConfigurer(
      ObjectProvider<OrganizationContextResolver> organizations) {
    return new WebMvcConfigurer() {
      @Override
      public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        if (organizations.getIfAvailable() == null) {
          resolvers.add(new OrganizationContextParameterGuard());
        }
      }
    };
  }
}
