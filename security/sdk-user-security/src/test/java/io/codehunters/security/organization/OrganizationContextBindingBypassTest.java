package io.codehunters.security.organization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jwt.JWTClaimsSet;
import io.codehunters.security.config.FakeKeycloak;
import io.codehunters.security.config.KeycloakSecurityAutoConfiguration;
import io.codehunters.web.errors.config.WebErrorsAutoConfiguration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.annotation.ImportCandidates;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.assertj.AssertableWebApplicationContext;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureWebMvc;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

/**
 * Regression tests for forged organization contexts: every {@link OrganizationContext} parameter
 * shape other than {@code @ActiveOrganization OrganizationContext} must fail closed instead of
 * being data-bound from attacker-controlled request data.
 */
class OrganizationContextBindingBypassTest {

  private static final String ACME_ID = "6f1c2a8e-0000-4000-8000-00000000a001";
  private static final String VICTIM_ID = "6f1c2a8e-0000-4000-8000-00000000b666";
  private static final String FORGED_QUERY = "?id=" + VICTIM_ID + "&alias=victim&roles=org-admin";
  private static final String FORGED_BODY =
      "{\"id\":\"" + VICTIM_ID + "\",\"alias\":\"victim\",\"roles\":[\"org-admin\"]}";
  private static final String GUARD_AUTO_CONFIGURATION =
      "io.codehunters.security.config.OrganizationContextGuardAutoConfiguration";
  private static final String ORG_CLIENT = "sentinel-org";

  private final FakeKeycloak keycloak = new FakeKeycloak();

  private final WebApplicationContextRunner runner =
      new WebApplicationContextRunner()
          .withConfiguration(
              AutoConfigurations.of(
                  JacksonAutoConfiguration.class,
                  WebErrorsAutoConfiguration.class,
                  KeycloakSecurityAutoConfiguration.class))
          .withUserConfiguration(BypassService.class)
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
  void should_fail_closed_when_parameter_has_no_annotation() {
    runner.run(context -> assertFailsClosed(context, secured(get("/bypass/plain" + FORGED_QUERY))));
  }

  @Test
  void should_fail_closed_when_parameter_is_optional() {
    runner.run(
        context -> assertFailsClosed(context, secured(get("/bypass/optional" + FORGED_QUERY))));
  }

  @Test
  void should_fail_closed_when_parameter_is_model_attribute() {
    runner.run(context -> assertFailsClosed(context, secured(get("/bypass/model" + FORGED_QUERY))));
  }

  @Test
  void should_fail_closed_when_parameter_is_request_body() {
    runner.run(
        context ->
            assertFailsClosed(
                context,
                secured(
                    post("/bypass/body" + FORGED_QUERY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(FORGED_BODY))));
  }

  @Test
  void should_fail_closed_when_security_is_disabled() {
    runner
        .withPropertyValues("codehunters.security.enabled=false")
        .run(context -> assertFailsClosed(context, plain(get("/bypass/active" + FORGED_QUERY))));
  }

  @Test
  void should_fail_closed_when_keycloak_auto_configuration_is_absent() throws Exception {
    new WebApplicationContextRunner()
        .withConfiguration(
            AutoConfigurations.of(
                JacksonAutoConfiguration.class,
                WebErrorsAutoConfiguration.class,
                guardAutoConfiguration()))
        .withUserConfiguration(BypassService.class)
        .run(context -> assertFailsClosed(context, plain(get("/bypass/active" + FORGED_QUERY))));
  }

  @Test
  void should_register_guard_for_web_mvc_test_slices() {
    assertThat(ImportCandidates.load(AutoConfigureWebMvc.class, getClass().getClassLoader()))
        .contains(GUARD_AUTO_CONFIGURATION);
  }

  @Test
  void should_resolve_the_verified_organization_when_parameter_is_declared_correctly() {
    runner.run(
        context -> {
          mockMvc(context, true)
              .perform(bearer(get("/bypass/active" + FORGED_QUERY).header("X-Tenant-Id", "acme")))
              .andExpect(status().isOk())
              .andExpect(content().string(ACME_ID + ":acme:"));
          assertThat(context.getBean(Probe.class).received()).isNotNull();
        });
  }

  private static Class<?> guardAutoConfiguration() throws ClassNotFoundException {
    return Class.forName(GUARD_AUTO_CONFIGURATION);
  }

  private void assertFailsClosed(AssertableWebApplicationContext context, SecuredRequest request)
      throws Exception {
    MockMvc mvc = mockMvc(context, request.secured());
    int status = mvc.perform(request.builder()).andReturn().getResponse().getStatus();

    assertThat(context.getBean(Probe.class).received()).isNull();
    assertThat(status).isEqualTo(500);
  }

  private SecuredRequest secured(MockHttpServletRequestBuilder request) {
    return new SecuredRequest(bearer(request.header("X-Tenant-Id", "acme")), true);
  }

  private static SecuredRequest plain(MockHttpServletRequestBuilder request) {
    return new SecuredRequest(request.header("X-Tenant-Id", "acme"), false);
  }

  private MockHttpServletRequestBuilder bearer(MockHttpServletRequestBuilder request) {
    return request.header("Authorization", "Bearer " + keycloak.token(acmeWithId()));
  }

  private static Consumer<JWTClaimsSet.Builder> acmeWithId() {
    return claims -> claims.claim(OrganizationClaim.NAME, Map.of("acme", Map.of("id", ACME_ID)));
  }

  private static MockMvc mockMvc(AssertableWebApplicationContext context, boolean secured) {
    var builder = MockMvcBuilders.webAppContextSetup(context);
    return secured ? builder.apply(springSecurity()).build() : builder.build();
  }

  private record SecuredRequest(MockHttpServletRequestBuilder builder, boolean secured) {}

  /** Records the context a controller received, so a test can prove the controller never ran. */
  static final class Probe {

    private final AtomicReference<Object> received = new AtomicReference<>();

    void record(Object context) {
      received.set(context);
    }

    Object received() {
      return received.get();
    }
  }

  @Configuration(proxyBeanMethods = false)
  @EnableWebMvc
  @Import({BypassController.class, Probe.class})
  static class BypassService {}

  @RestController
  static class BypassController {

    private final Probe probe;

    BypassController(Probe probe) {
      this.probe = probe;
    }

    @GetMapping("/bypass/active")
    String active(@ActiveOrganization OrganizationContext organization) {
      probe.record(organization);
      return organization.id()
          + ":"
          + organization.alias()
          + ":"
          + String.join(",", organization.roles());
    }

    @GetMapping("/bypass/plain")
    String plain(OrganizationContext organization) {
      probe.record(organization);
      return organization.alias();
    }

    @GetMapping("/bypass/optional")
    String optional(@ActiveOrganization Optional<OrganizationContext> organization) {
      probe.record(organization);
      return organization.map(OrganizationContext::alias).orElse("none");
    }

    @GetMapping("/bypass/model")
    String model(@ModelAttribute OrganizationContext organization) {
      probe.record(organization);
      return organization.alias();
    }

    @PostMapping("/bypass/body")
    String body(@RequestBody OrganizationContext organization) {
      probe.record(organization);
      return organization.alias();
    }
  }
}
