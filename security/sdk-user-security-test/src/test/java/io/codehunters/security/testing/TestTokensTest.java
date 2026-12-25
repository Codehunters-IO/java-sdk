package io.codehunters.security.testing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import io.codehunters.security.organization.OrganizationClaim;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class TestTokensTest {

  private static final String REALM = "sentinel";
  private static final String AUDIENCE = "sentinel-api";
  private static final String MACHINE_CLIENT = "sentinel-machine-acme";

  private final TestRealm realm = TestRealm.start(REALM, AUDIENCE);

  @AfterEach
  void tearDown() {
    realm.close();
  }

  @Test
  void should_sign_a_user_token_the_realm_jwks_verifies_when_user_is_minted() throws Exception {
    JWTClaimsSet claims = verified(realm.tokens().user(TestTokens.ACME));

    assertThat(claims.getIssuer()).isEqualTo(realm.url() + "/realms/" + REALM);
    assertThat(claims.getIssuer()).isEqualTo(realm.issuer());
    assertThat(claims.getAudience()).containsExactly(AUDIENCE);
    assertThat(claims.getSubject()).isNotBlank();
    assertThat(claims.getIssueTime()).isNotNull();
    assertThat(claims.getExpirationTime()).isAfter(Instant.now().plusSeconds(200));
    assertThat(claims.getStringClaim("typ")).isEqualTo("Bearer");
    assertThat(claims.getClaim(OrganizationClaim.NAME))
        .isEqualTo(Map.of(TestTokens.ACME, Map.of("id", TestTokens.ACME_ID)));
  }

  @Test
  void should_carry_azp_and_service_account_subject_when_machine_is_minted() throws Exception {
    JWTClaimsSet claims = verified(realm.tokens().machine(MACHINE_CLIENT, TestTokens.ACME));

    assertThat(claims.getStringClaim("azp")).isEqualTo(MACHINE_CLIENT);
    assertThat(claims.getSubject()).isEqualTo("service-account-" + MACHINE_CLIENT);
    assertThat(claims.getClaim(OrganizationClaim.NAME))
        .isEqualTo(Map.of(TestTokens.ACME, Map.of("id", TestTokens.ACME_ID)));
  }

  @Test
  void should_omit_the_organization_claim_when_without_organization_claim() throws Exception {
    JWTClaimsSet claims = verified(realm.tokens().withoutOrganizationClaim());

    assertThat(claims.getClaims()).doesNotContainKey(OrganizationClaim.NAME);
    assertThat(claims.getStringClaim("typ")).isEqualTo("Bearer");
  }

  @Test
  void should_carry_an_alias_array_when_aliases_only() throws Exception {
    JWTClaimsSet claims = verified(realm.tokens().aliasesOnly(TestTokens.ACME));

    assertThat(claims.getClaim(OrganizationClaim.NAME)).isEqualTo(List.of(TestTokens.ACME));
  }

  @Test
  void should_drop_only_the_selected_id_when_without_id_for() throws Exception {
    JWTClaimsSet claims = verified(realm.tokens().withoutIdFor(TestTokens.ACME));

    assertThat(claims.getClaim(OrganizationClaim.NAME))
        .isEqualTo(
            Map.of(
                TestTokens.ACME, Map.of(), TestTokens.GLOBEX, Map.of("id", TestTokens.GLOBEX_ID)));
  }

  @Test
  void should_give_other_aliases_a_stable_id_when_not_a_named_constant() throws Exception {
    JWTClaimsSet claims = verified(realm.tokens().user("initech"));

    assertThat(TestTokens.idOf("initech"))
        .isEqualTo(TestTokens.idOf("initech"))
        .isNotIn(TestTokens.ACME_ID, TestTokens.GLOBEX_ID);
    assertThat(claims.getClaim(OrganizationClaim.NAME))
        .isEqualTo(Map.of("initech", Map.of("id", TestTokens.idOf("initech"))));
  }

  @Test
  void should_return_the_spring_properties_of_the_realm_when_asked() {
    assertThat(realm.properties())
        .containsExactlyInAnyOrderEntriesOf(
            Map.of(
                "codehunters.security.url",
                realm.url(),
                "codehunters.security.realm",
                REALM,
                "codehunters.security.allow-insecure-http",
                "true",
                "codehunters.security.audiences[0]",
                AUDIENCE));
    assertThatThrownBy(() -> realm.properties().put("x", "y"))
        .isInstanceOf(UnsupportedOperationException.class);
    assertThat(realm.audience()).isEqualTo(AUDIENCE);
    assertThat(realm.name()).isEqualTo(REALM);
  }

  @Test
  void should_reject_blank_coordinates_when_starting() {
    assertThatThrownBy(() -> TestRealm.start(" ", AUDIENCE))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> TestRealm.start(REALM, null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private JWTClaimsSet verified(String token) throws Exception {
    SignedJWT jwt = SignedJWT.parse(token);
    JWKSet keys = JWKSet.parse(fetch(realm.jwksUri()));
    var key = keys.getKeyByKeyId(jwt.getHeader().getKeyID()).toRSAKey();
    assertThat(jwt.verify(new RSASSAVerifier(key))).isTrue();
    return jwt.getJWTClaimsSet();
  }

  private static String fetch(String uri) throws Exception {
    try (HttpClient client = HttpClient.newHttpClient()) {
      HttpResponse<String> response =
          client.send(
              HttpRequest.newBuilder(URI.create(uri)).build(),
              HttpResponse.BodyHandlers.ofString());
      assertThat(response.statusCode()).isEqualTo(200);
      return response.body();
    }
  }
}
