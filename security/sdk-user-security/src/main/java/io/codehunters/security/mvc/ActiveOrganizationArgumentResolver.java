package io.codehunters.security.mvc;

import io.codehunters.security.organization.ActiveOrganization;
import io.codehunters.security.organization.OrganizationContext;
import io.codehunters.security.organization.OrganizationContextResolver;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Objects;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * Injects the request's {@link OrganizationContext} into controller parameters annotated with
 * {@link ActiveOrganization}. Never yields {@code null}: a request that may not act for the
 * selected organization fails with a 403 before the controller runs.
 */
public class ActiveOrganizationArgumentResolver implements HandlerMethodArgumentResolver {

  private final OrganizationContextResolver resolver;

  /**
   * Creates the argument resolver.
   *
   * @param resolver resolves and caches the organization of the request
   */
  public ActiveOrganizationArgumentResolver(OrganizationContextResolver resolver) {
    this.resolver = Objects.requireNonNull(resolver, "resolver");
  }

  @Override
  public boolean supportsParameter(MethodParameter parameter) {
    return parameter.hasParameterAnnotation(ActiveOrganization.class)
        && OrganizationContext.class.isAssignableFrom(parameter.getParameterType());
  }

  @Override
  public Object resolveArgument(
      MethodParameter parameter,
      ModelAndViewContainer mavContainer,
      NativeWebRequest webRequest,
      WebDataBinderFactory binderFactory) {
    HttpServletRequest request = webRequest.getNativeRequest(HttpServletRequest.class);
    return resolver.resolve(Objects.requireNonNull(request, "servlet request"));
  }
}
