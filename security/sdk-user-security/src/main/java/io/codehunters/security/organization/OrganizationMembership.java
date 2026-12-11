package io.codehunters.security.organization;

import static java.util.stream.Collectors.toUnmodifiableMap;
import static java.util.stream.Collectors.toUnmodifiableSet;

import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * One organization the verified token grants, as one entry of Keycloak's {@code organization}
 * claim.
 *
 * @param alias the organization alias, the key of the claim entry
 * @param id the organization id, or {@code null} when the claim carries aliases only
 * @param clientRoles roles per client from the entry's own {@code resource_access}
 */
public record OrganizationMembership(
    String alias, String id, Map<String, Set<String>> clientRoles) {

  private static final String ID = "id";
  private static final String RESOURCE_ACCESS = "resource_access";
  private static final String ROLES = "roles";

  /** Requires an alias and freezes the roles. */
  public OrganizationMembership {
    Objects.requireNonNull(alias, "alias");
    clientRoles = Map.copyOf(clientRoles);
  }

  /**
   * A membership known only by its alias: the default array shape of the claim.
   *
   * @param alias the organization alias
   * @return the membership, without id and roles
   */
  public static OrganizationMembership aliasOnly(String alias) {
    return new OrganizationMembership(alias, null, Map.of());
  }

  /**
   * A membership from an entry of the alias-keyed claim shape.
   *
   * @param alias the key of the entry
   * @param entry the entry value; an object with {@code id} and {@code resource_access}
   * @return the membership; alias-only when the entry is not an object
   */
  public static OrganizationMembership of(String alias, Object entry) {
    if (!(entry instanceof Map<?, ?> attributes)) {
      return aliasOnly(alias);
    }
    return new OrganizationMembership(
        alias, text(attributes.get(ID)), clientRoles(attributes.get(RESOURCE_ACCESS)));
  }

  /**
   * Whether a selector names this organization, by alias or by id. Case-sensitive.
   *
   * @param selector the requested organization
   * @return whether it matches
   */
  public boolean matches(String selector) {
    return alias.equals(selector) || (id != null && id.equals(selector));
  }

  /**
   * Roles of one client inside this organization.
   *
   * @param client the org-scoped role client; blank or {@code null} yields no roles
   * @return the roles, possibly empty
   */
  public Set<String> roles(String client) {
    if (client == null || client.isBlank()) {
      return Set.of();
    }
    return clientRoles.getOrDefault(client, Set.of());
  }

  private static String text(Object value) {
    return value instanceof String text && !text.isBlank() ? text : null;
  }

  private static Map<String, Set<String>> clientRoles(Object resourceAccess) {
    if (!(resourceAccess instanceof Map<?, ?> clients)) {
      return Map.of();
    }
    return clients.entrySet().stream()
        .filter(client -> client.getKey() instanceof String && client.getValue() instanceof Map)
        .collect(
            toUnmodifiableMap(
                client -> (String) client.getKey(),
                client -> roles((Map<?, ?>) client.getValue())));
  }

  private static Set<String> roles(Map<?, ?> holder) {
    if (!(holder.get(ROLES) instanceof Collection<?> roles)) {
      return Set.of();
    }
    return roles.stream()
        .filter(String.class::isInstance)
        .map(String.class::cast)
        .collect(toUnmodifiableSet());
  }
}
