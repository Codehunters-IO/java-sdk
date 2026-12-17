package io.codehunters.security.mvc;

import io.codehunters.security.organization.OrganizationContext;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * Claims every {@link OrganizationContext} and {@link
 * io.codehunters.security.organization.ActiveOrganization} parameter when no {@link
 * io.codehunters.security.organization.OrganizationContextResolver} is registered (security
 * disabled, {@code @WebMvcTest} slices) and fails the request, so the parameter is never data-bound
 * from request parameters.
 */
public class OrganizationContextParameterGuard implements HandlerMethodArgumentResolver {

  private static final String NO_RESOLVER =
      "no OrganizationContextResolver is registered: @ActiveOrganization needs the codehunters"
          + " security auto-configuration";

  /** Creates the guard. */
  public OrganizationContextParameterGuard() {}

  @Override
  public boolean supportsParameter(MethodParameter parameter) {
    return OrganizationContextParameters.isClaimed(parameter);
  }

  @Override
  public Object resolveArgument(
      MethodParameter parameter,
      ModelAndViewContainer mavContainer,
      NativeWebRequest webRequest,
      WebDataBinderFactory binderFactory) {
    throw new IllegalStateException(NO_RESOLVER);
  }
}
