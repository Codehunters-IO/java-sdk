package io.codehunters.security.organization;

import io.codehunters.security.KeycloakAuthenticationToken;
import io.codehunters.security.config.OrganizationProperties;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Resolves the organization a request acts for. The selector header (default {@code X-Tenant-Id})
 * is only a request; the grant is the {@code organization} claim of the access token Spring
 * Security already verified, read from the {@link KeycloakAuthenticationToken} in the security
 * context. The selector must equal the alias or the id of one granted organization, exactly.
 *
 * <p>The result is cached in a request attribute, so the token is read once per request. Denials
 * throw {@link OrganizationAccessDeniedException} and are logged at WARN with their code only.
 */
public class OrganizationContextResolver {

  /** Request attribute holding the resolved {@link OrganizationContext}. */
  public static final String ATTRIBUTE = OrganizationContext.class.getName();

  private static final Logger log = LoggerFactory.getLogger(OrganizationContextResolver.class);

  private final OrganizationProperties properties;

  /**
   * Creates the resolver.
   *
   * @param properties the organization configuration
   */
  public OrganizationContextResolver(OrganizationProperties properties) {
    this.properties = Objects.requireNonNull(properties, "properties");
  }

  /**
   * The organization the request acts for, resolved on the first call and cached afterwards.
   *
   * @param request the current request
   * @return the organization context, never {@code null}
   * @throws OrganizationAccessDeniedException when no organization is selected, the token does not
   *     grant it, or the token carries no id for it while ids are required
   */
  public OrganizationContext resolve(HttpServletRequest request) {
    if (request.getAttribute(ATTRIBUTE) instanceof OrganizationContext cached) {
      return cached;
    }
    try {
      OrganizationContext context = context(granted(selector(request)));
      request.setAttribute(ATTRIBUTE, context);
      return context;
    } catch (OrganizationAccessDeniedException denied) {
      log.warn("Organization access denied: {}", denied.code());
      throw denied;
    }
  }

  private String selector(HttpServletRequest request) {
    String value = request.getHeader(properties.header());
    if (value == null || value.isBlank()) {
      throw OrganizationAccessDeniedException.required();
    }
    return value;
  }

  private static OrganizationMembership granted(String selector) {
    return OrganizationClaim.parse(verifiedClaim()).stream()
        .filter(membership -> membership.matches(selector))
        .findFirst()
        .orElseThrow(OrganizationAccessDeniedException::notGranted);
  }

  private static Object verifiedClaim() {
    if (SecurityContextHolder.getContext().getAuthentication()
        instanceof KeycloakAuthenticationToken token) {
      return token.getToken().getClaims().get(OrganizationClaim.NAME);
    }
    return null;
  }

  private OrganizationContext context(OrganizationMembership membership) {
    if (properties.requireId() && membership.id() == null) {
      throw OrganizationAccessDeniedException.idMissing();
    }
    return new OrganizationContext(
        membership.id(), membership.alias(), membership.roles(properties.roleClient()));
  }
}
