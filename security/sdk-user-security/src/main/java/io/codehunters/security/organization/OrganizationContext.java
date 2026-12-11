package io.codehunters.security.organization;

import java.util.Objects;
import java.util.Set;

/**
 * The organization a request acts for: selected by the caller, granted by the verified token.
 * Persist {@link #id()}, never the alias: an alias can name another organization once the first is
 * deleted.
 *
 * @param id the organization id; {@code null} only when {@code
 *     codehunters.security.organization.require-id=false} and the token carries aliases only
 * @param alias the organization alias
 * @param roles the caller's roles inside this organization, from the configured org role client
 */
public record OrganizationContext(String id, String alias, Set<String> roles) {

  /** Requires an alias and freezes the roles. */
  public OrganizationContext {
    Objects.requireNonNull(alias, "alias");
    roles = Set.copyOf(roles);
  }

  @Override
  public String toString() {
    return "OrganizationContext[id=%s, alias=%s]".formatted(id, alias);
  }
}
