package io.codehunters.security.organization;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Parser of Keycloak's {@code organization} claim. Keycloak 26.7 emits three shapes: an array of
 * aliases (the default), an object keyed by alias whose entries carry {@code id} and, with group
 * role mappings, {@code resource_access} (once "Add organization id" or attributes is on), and a
 * bare alias string (single-valued mapper). Read the raw claim with {@code
 * jwt.getClaims().get("organization")}: it is not always an object.
 */
public final class OrganizationClaim {

  /** Name of the claim in Keycloak access tokens. */
  public static final String NAME = "organization";

  private OrganizationClaim() {}

  /**
   * The memberships a raw claim value grants. Blank and non-string aliases are skipped.
   *
   * @param raw the claim value, any of the three shapes, or {@code null}
   * @return the memberships, empty when the claim is absent or of an unknown shape
   */
  public static List<OrganizationMembership> parse(Object raw) {
    return switch (raw) {
      case Map<?, ?> entries ->
          entries.entrySet().stream()
              .filter(entry -> isAlias(entry.getKey()))
              .map(entry -> OrganizationMembership.of((String) entry.getKey(), entry.getValue()))
              .toList();
      case Collection<?> aliases ->
          aliases.stream()
              .filter(OrganizationClaim::isAlias)
              .map(alias -> OrganizationMembership.aliasOnly((String) alias))
              .toList();
      case String alias when isAlias(alias) -> List.of(OrganizationMembership.aliasOnly(alias));
      case null, default -> List.of();
    };
  }

  private static boolean isAlias(Object value) {
    return value instanceof String alias && !alias.isBlank();
  }
}
