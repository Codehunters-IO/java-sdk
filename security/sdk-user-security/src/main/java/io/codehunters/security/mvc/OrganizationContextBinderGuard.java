package io.codehunters.security.mvc;

import io.codehunters.security.organization.OrganizationContext;
import java.util.Optional;
import org.springframework.core.ResolvableType;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.InitBinder;

/**
 * Refuses to create a data binder for an {@link OrganizationContext}: annotation-driven processors
 * ({@code @ModelAttribute}, {@code @RequestBody}) run before custom argument resolvers, so this is
 * the only point where those shapes can be stopped before request data reaches them.
 */
@ControllerAdvice
public class OrganizationContextBinderGuard {

  private static final String BINDING_REFUSED =
      "OrganizationContext must not be data-bound from the request";

  /** Creates the guard. */
  public OrganizationContextBinderGuard() {}

  /**
   * Fails when the binder targets an {@link OrganizationContext}; returns without side effects
   * otherwise.
   *
   * @param binder the binder Spring MVC is about to use
   */
  @InitBinder
  public void refuseOrganizationContext(WebDataBinder binder) {
    if (binder.getTarget() instanceof OrganizationContext
        || targetsContext(binder.getTargetType())) {
      throw new IllegalStateException(BINDING_REFUSED);
    }
  }

  private static boolean targetsContext(ResolvableType type) {
    if (type == null) {
      return false;
    }
    Class<?> raw = type.toClass();
    return OrganizationContext.class.isAssignableFrom(raw)
        || (raw == Optional.class
            && OrganizationContext.class.isAssignableFrom(type.getGeneric(0).toClass()));
  }
}
