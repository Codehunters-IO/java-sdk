package io.codehunters.security.mvc;

import io.codehunters.security.organization.ActiveOrganization;
import io.codehunters.security.organization.OrganizationContext;
import org.springframework.core.MethodParameter;

/** Which controller parameters the organization resolvers claim, and which shape they accept. */
final class OrganizationContextParameters {

  private static final String UNSUPPORTED_SHAPE =
      "OrganizationContext parameters must be declared as @ActiveOrganization OrganizationContext";

  private OrganizationContextParameters() {}

  /** Every {@link ActiveOrganization} parameter and every (optional) OrganizationContext one. */
  static boolean isClaimed(MethodParameter parameter) {
    return parameter.hasParameterAnnotation(ActiveOrganization.class)
        || OrganizationContext.class.isAssignableFrom(
            parameter.nestedIfOptional().getNestedParameterType());
  }

  /**
   * Fails closed unless the parameter is exactly {@code @ActiveOrganization OrganizationContext}.
   */
  static void requireSupportedShape(MethodParameter parameter) {
    if (!parameter.hasParameterAnnotation(ActiveOrganization.class)
        || parameter.getParameterType() != OrganizationContext.class) {
      throw new IllegalStateException(UNSUPPORTED_SHAPE);
    }
  }
}
