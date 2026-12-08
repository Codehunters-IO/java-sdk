package io.codehunters.security.organization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jwt.JWTClaimsSet;
import io.codehunters.security.CurrentPrincipal;
import io.codehunters.security.KeycloakPrincipal;
import io.codehunters.security.config.FakeKeycloak;
import io.codehunters.security.config.KeycloakSecurityAutoConfiguration;
import io.codehunters.web.errors.config.WebErrorsAutoConfiguration;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

@ExtendWith(OutputCaptureExtension.class)
class OrganizationContextEndToEndTest {

  private static final String ACME_ID = "6f1c2a8e-0000-4000-8000-00000000a001";
  private static final String ORG_CLIENT = "sentinel-org";
  private static final String MACHINE_CLIENT = "machine-acme";

  private final FakeKeycloak keycloak = new FakeKeycloak();

  private final WebApplicationContextRunner runner =
      new WebApplicationContextRunner()
          .withConfiguration(
              AutoConfigurations.of(
                  JacksonAutoConfiguration.class,
                  WebErrorsAutoConfiguration.class,
                  KeycloakSecurityAutoConfiguration.class))
          .withUserConfiguration(SampleService.class)
          .withPropertyValues(
              "codehunters.security.url=" + keycloak.url(),
              "codehunters.security.allow-insecure-http=true",
              "codehunters.security.realm=" + FakeKeycloak.REALM,
              "codehunters.security.audiences[0]=" + FakeKeycloak.CLIENT_ID,
              "codehunters.security.role-clients[0]=sentinel",
              "codehunters.security.organization.role-client=" + ORG_CLIENT);

  @AfterEach
  void tearDown() {
    keycloak.close();
  }

  @Test
  void should_answer_403_when_x_tenant_id_is_absent(CapturedOutput output) {
    expect(get("/sample/org"), acmeWithId(), status().isForbidden());

    assertThat(output).contains(OrganizationAccessDeniedException.REQUIRED);
  }

  @Test
  void should_answer_403_when_x_tenant_id_is_not_in_the_organization_claim(CapturedOutput output) {
    expect(
        get("/sample/org").header("X-Tenant-Id", "globex"), acmeWithId(), status().isForbidden());

    assertThat(output)
        .contains(OrganizationAccessDeniedException.NOT_GRANTED)
        .doesNotContain("globex");
  }

  @Test
  void should_answer_403_when_token_has_no_organization_claim() {
    expect(get("/sample/org").header("X-Tenant-Id", "acme"), claims -> {}, status().isForbidden());
  }

  @Test
  void should_answer_403_when_require_id_is_on_and_claim_has_no_id(CapturedOutput output) {
    expect(
        get("/sample/org").header("X-Tenant-Id", "acme"),
        claims -> claims.claim(OrganizationClaim.NAME, List.of("acme")),
        status().isForbidden());

    assertThat(output).contains(OrganizationAccessDeniedException.ID_MISSING);
  }

  @Test
  void should_resolve_alias_and_id_when_claim_is_an_alias_keyed_map() {
    expect(
        get("/sample/org").header("X-Tenant-Id", "acme"),
        acmeWithId(),
        status().isOk(),
        ACME_ID + ":acme:");
  }

  @Test
  void should_resolve_machine_client_when_hardcoded_organization_claim_matches() {
    expect(
        get("/sample/org").header("X-Tenant-Id", "acme"),
        machine(),
        status().isOk(),
        ACME_ID + ":acme:");
  }

  @Test
  void should_answer_403_when_machine_client_names_another_organization() {
    expect(get("/sample/org").header("X-Tenant-Id", "globex"), machine(), status().isForbidden());
  }

  @Test
  void should_answer_403_problem_document_when_the_organization_is_denied() {
    runner.run(
        context ->
            mockMvc(context)
                .perform(bearer(get("/sample/org"), keycloak.token(acmeWithId())))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403)));
  }

  @Test
  void should_expose_org_roles_of_the_role_client_when_entry_carries_them() {
    Consumer<JWTClaimsSet.Builder> claims =
        claim(
            Map.of(
                "acme",
                Map.of(
                    "id",
                    ACME_ID,
                    "resource_access",
                    Map.of(ORG_CLIENT, Map.of("roles", List.of("org-admin"))))));

    expect(
        get("/sample/org").header("X-Tenant-Id", "acme"),
        claims,
        status().isOk(),
        ACME_ID + ":acme:org-admin");
  }

  @Test
  void should_fail_startup_when_org_role_client_is_listed_in_role_clients() {
    runner
        .withPropertyValues("codehunters.security.role-clients[1]=" + ORG_CLIENT)
        .run(
            context ->
                assertThat(context.getStartupFailure())
                    .rootCause()
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("codehunters.security.organization.role-client"));
  }

  @Test
  void should_leave_endpoints_without_active_organization_reachable_when_header_is_absent() {
    expect(get("/api/me"), acmeWithId(), status().isOk(), "user-1");
  }

  private void expect(
      MockHttpServletRequestBuilder request,
      Consumer<JWTClaimsSet.Builder> claims,
      ResultMatcher status) {
    runner.run(
        context ->
            mockMvc(context).perform(bearer(request, keycloak.token(claims))).andExpect(status));
  }

  private void expect(
      MockHttpServletRequestBuilder request,
      Consumer<JWTClaimsSet.Builder> claims,
      ResultMatcher status,
      String body) {
    runner.run(
        context ->
            mockMvc(context)
                .perform(bearer(request, keycloak.token(claims)))
                .andExpect(status)
                .andExpect(content().string(body)));
  }

  private static Consumer<JWTClaimsSet.Builder> acmeWithId() {
    return claim(Map.of("acme", Map.of("id", ACME_ID)));
  }

  private static Consumer<JWTClaimsSet.Builder> machine() {
    return claims ->
        claims
            .subject("service-account-" + MACHINE_CLIENT)
            .claim("azp", MACHINE_CLIENT)
            .claim("preferred_username", "service-account-" + MACHINE_CLIENT)
            .claim(OrganizationClaim.NAME, Map.of("acme", Map.of("id", ACME_ID)));
  }

  private static Consumer<JWTClaimsSet.Builder> claim(Object organization) {
    return claims -> claims.claim(OrganizationClaim.NAME, organization);
  }

  private static MockMvc mockMvc(WebApplicationContext context) {
    return MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
  }

  private static MockHttpServletRequestBuilder bearer(
      MockHttpServletRequestBuilder request, String token) {
    return request.header("Authorization", "Bearer " + token);
  }

  @Configuration(proxyBeanMethods = false)
  @EnableWebMvc
  @Import(SampleController.class)
  static class SampleService {}

  @RestController
  static class SampleController {

    @GetMapping("/sample/org")
    String organization(@ActiveOrganization OrganizationContext organization) {
      return organization.id()
          + ":"
          + organization.alias()
          + ":"
          + String.join(",", organization.roles());
    }

    @GetMapping("/api/me")
    String me(@CurrentPrincipal KeycloakPrincipal principal) {
      return principal.userId();
    }
  }
}
