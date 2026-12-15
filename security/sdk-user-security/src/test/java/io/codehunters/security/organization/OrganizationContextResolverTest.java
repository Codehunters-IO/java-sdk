package io.codehunters.security.organization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.codehunters.security.KeycloakAuthenticationToken;
import io.codehunters.security.KeycloakPrincipal;
import io.codehunters.security.config.OrganizationProperties;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

class OrganizationContextResolverTest {

  private static final String ACME_ID = "6f1c2a8e-0000-4000-8000-00000000a001";
  private static final String ORG_CLIENT = "sentinel-org";
  private static final String HEADER = "X-Tenant-Id";

  private final OrganizationContextResolver resolver =
      new OrganizationContextResolver(new OrganizationProperties(HEADER, true, ORG_CLIENT));

  @AfterEach
  void clearContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void should_resolve_once_when_called_twice_in_the_same_request() {
    authenticate(Map.of("acme", Map.of("id", ACME_ID)));
    MockHttpServletRequest request = request("acme");

    OrganizationContext first = resolver.resolve(request);
    SecurityContextHolder.clearContext();

    assertThat(resolver.resolve(request)).isSameAs(first);
  }

  @Test
  void should_resolve_when_x_tenant_id_equals_the_organization_id() {
    authenticate(Map.of("acme", Map.of("id", ACME_ID)));

    assertThat(resolver.resolve(request(ACME_ID)))
        .isEqualTo(new OrganizationContext(ACME_ID, "acme", Set.of()));
  }

  @Test
  void should_resolve_when_require_id_is_off_and_claim_is_an_alias_array() {
    authenticate(List.of("acme", "globex"));
    var lenient =
        new OrganizationContextResolver(new OrganizationProperties(HEADER, false, ORG_CLIENT));

    assertThat(lenient.resolve(request("globex")))
        .isEqualTo(new OrganizationContext(null, "globex", Set.of()));
  }

  @Test
  void should_return_org_roles_only_from_the_active_organization_entry() {
    authenticate(
        Map.of(
            "acme",
            Map.of("id", ACME_ID, "resource_access", access("org-viewer")),
            "globex",
            Map.of(
                "id",
                "6f1c2a8e-0000-4000-8000-00000000b002",
                "resource_access",
                access("org-admin"))),
        Map.of(ORG_CLIENT, Map.of("roles", List.of("org-admin", "org-viewer"))));

    assertThat(resolver.resolve(request("acme")).roles()).containsExactly("org-viewer");
  }

  @Test
  void should_deny_when_authentication_is_not_a_keycloak_token() {
    SecurityContextHolder.getContext()
        .setAuthentication(new TestingAuthenticationToken("user-1", "n/a", "ROLE_USER"));

    assertThatThrownBy(() -> resolver.resolve(request("acme")))
        .isInstanceOfSatisfying(
            OrganizationAccessDeniedException.class,
            denied ->
                assertThat(denied.code()).isEqualTo(OrganizationAccessDeniedException.NOT_GRANTED));
  }

  @Test
  void should_deny_when_x_tenant_id_is_blank() {
    authenticate(Map.of("acme", Map.of("id", ACME_ID)));

    assertThatThrownBy(() -> resolver.resolve(request(" ")))
        .isInstanceOfSatisfying(
            OrganizationAccessDeniedException.class,
            denied ->
                assertThat(denied.code()).isEqualTo(OrganizationAccessDeniedException.REQUIRED));
  }

  @Test
  void should_not_cache_a_denial_when_the_request_is_denied() {
    MockHttpServletRequest request = request("acme");

    assertThatThrownBy(() -> resolver.resolve(request))
        .isInstanceOf(OrganizationAccessDeniedException.class);
    assertThat(request.getAttribute(OrganizationContextResolver.ATTRIBUTE)).isNull();
  }

  private static Map<String, Object> access(String role) {
    return Map.of(ORG_CLIENT, Map.of("roles", List.of(role)));
  }

  private static MockHttpServletRequest request(String selector) {
    var request = new MockHttpServletRequest();
    request.addHeader(HEADER, selector);
    return request;
  }

  private static void authenticate(Object organization) {
    authenticate(organization, Map.of());
  }

  private static void authenticate(Object organization, Map<String, Object> resourceAccess) {
    Jwt jwt =
        Jwt.withTokenValue("token")
            .header("alg", "RS256")
            .subject("user-1")
            .claim(OrganizationClaim.NAME, organization)
            .claim("resource_access", resourceAccess)
            .build();
    var principal =
        new KeycloakPrincipal("user-1", "alice", null, null, null, null, null, null, null);
    SecurityContextHolder.getContext()
        .setAuthentication(new KeycloakAuthenticationToken(jwt, principal, List.of()));
  }
}
