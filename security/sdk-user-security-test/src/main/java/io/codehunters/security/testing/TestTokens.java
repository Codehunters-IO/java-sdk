package io.codehunters.security.testing;

import com.nimbusds.jwt.JWTClaimsSet;
import io.codehunters.security.organization.OrganizationClaim;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Builders for the access tokens the organization cases need, signed by a {@link TestRealm}. Every
 * token carries the realm's {@code iss} and {@code aud}, a {@code sub}, {@code iat}, an {@code exp}
 * five minutes ahead and {@code typ=Bearer}, the shape Keycloak gives access tokens.
 *
 * <p>Organizations are synthetic: {@link #ACME} and {@link #GLOBEX} with fixed ids. Any other alias
 * gets a stable id derived from its name.
 */
public final class TestTokens {

  /** The organization the positive cases belong to. */
  public static final String ACME = "acme";

  /** The organization nobody in the cases is granted. */
  public static final String GLOBEX = "globex";

  /** Fixed id of {@link #ACME}. */
  public static final String ACME_ID = "6f1c2a8e-0000-4000-8000-00000000a001";

  /** Fixed id of {@link #GLOBEX}. */
  public static final String GLOBEX_ID = "6f1c2a8e-0000-4000-8000-00000000b002";

  private static final String USER = "test-user";
  private static final long LIFETIME_SECONDS = 300;

  private final TestRealm realm;

  TestTokens(TestRealm realm) {
    this.realm = realm;
  }

  /**
   * The id a token gives an organization.
   *
   * @param alias the organization alias
   * @return {@link #ACME_ID}, {@link #GLOBEX_ID}, or a stable id derived from the alias
   */
  public static String idOf(String alias) {
    return switch (alias) {
      case ACME -> ACME_ID;
      case GLOBEX -> GLOBEX_ID;
      default -> UUID.nameUUIDFromBytes(alias.getBytes(StandardCharsets.UTF_8)).toString();
    };
  }

  /**
   * A user who belongs to one organization, claim shaped as Keycloak's alias-keyed map.
   *
   * @param alias the organization the user belongs to
   * @return the signed token
   */
  public String user(String alias) {
    return sign(claims -> claims.claim(OrganizationClaim.NAME, granted(alias)));
  }

  /**
   * A client-credentials token of a machine client whose organization claim is hardcoded.
   *
   * @param clientId the machine client, carried as {@code azp}
   * @param alias the organization the client acts for
   * @return the signed token, {@code sub = service-account-<clientId>}
   */
  public String machine(String clientId, String alias) {
    String account = "service-account-" + clientId;
    return sign(
        claims ->
            claims
                .subject(account)
                .claim("azp", clientId)
                .claim("preferred_username", account)
                .claim(OrganizationClaim.NAME, granted(alias)));
  }

  /**
   * A valid user token with no organization claim at all.
   *
   * @return the signed token
   */
  public String withoutOrganizationClaim() {
    return sign(claims -> {});
  }

  /**
   * A user token whose organization claim is Keycloak's default array of aliases, without ids.
   *
   * @param aliases the organizations listed
   * @return the signed token
   */
  public String aliasesOnly(String... aliases) {
    return sign(claims -> claims.claim(OrganizationClaim.NAME, List.of(aliases)));
  }

  /**
   * A user token granting {@link #ACME} and {@link #GLOBEX} with their ids, except that the entry
   * for {@code alias} carries no id.
   *
   * @param alias the organization whose id is left out
   * @return the signed token
   */
  public String withoutIdFor(String alias) {
    Map<String, Object> organizations = new LinkedHashMap<>();
    organizations.put(ACME, Map.of("id", ACME_ID));
    organizations.put(GLOBEX, Map.of("id", GLOBEX_ID));
    organizations.put(alias, Map.of());
    return sign(claims -> claims.claim(OrganizationClaim.NAME, organizations));
  }

  private static Map<String, Object> granted(String alias) {
    return Map.of(alias, Map.of("id", idOf(alias)));
  }

  private String sign(Consumer<JWTClaimsSet.Builder> customizer) {
    Instant now = Instant.now();
    var claims =
        new JWTClaimsSet.Builder()
            .issuer(realm.issuer())
            .audience(realm.audience())
            .subject(USER)
            .issueTime(Date.from(now))
            .expirationTime(Date.from(now.plusSeconds(LIFETIME_SECONDS)))
            .claim("preferred_username", USER)
            .claim("sid", UUID.randomUUID().toString())
            .claim("typ", "Bearer")
            .claim("realm_access", Map.of("roles", List.of("user")));
    customizer.accept(claims);
    return realm.sign(claims.build());
  }
}
