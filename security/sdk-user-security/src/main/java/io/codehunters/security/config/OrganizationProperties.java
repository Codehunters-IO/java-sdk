package io.codehunters.security.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuration of the active-organization resolution, bound from {@code
 * codehunters.security.organization}. Kept apart from {@link KeycloakSecurityProperties} so that
 * record's canonical constructor stays stable.
 *
 * @param header request header that selects the organization; its value is an alias or an id
 * @param requireId deny an organization the token grants without its id. Persisted references need
 *     the id: an alias can name another organization once the first is deleted
 * @param roleClient org-scoped client whose roles are read from the active organization's entry of
 *     the {@code organization} claim; blank reads no org roles. It must not be one of {@code
 *     codehunters.security.role-clients}: Keycloak also copies organization-group roles into the
 *     top-level {@code resource_access}, where they would apply to every organization
 */
@ConfigurationProperties("codehunters.security.organization")
public record OrganizationProperties(
    @DefaultValue("X-Tenant-Id") String header,
    @DefaultValue("true") boolean requireId,
    @DefaultValue("") String roleClient) {

  /** Requires a header name; a missing role client reads as blank. */
  public OrganizationProperties {
    if (header == null || header.isBlank()) {
      throw new IllegalArgumentException("codehunters.security.organization.header is required");
    }
    roleClient = roleClient == null ? "" : roleClient.strip();
  }
}
