package io.codehunters.security.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import io.codehunters.security.config.FakeKeycloak;
import io.codehunters.security.config.KeycloakSecurityAutoConfiguration;
import jakarta.servlet.Filter;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

class NoStoreCacheControlFilterTest {

  private final FakeKeycloak keycloak = new FakeKeycloak();

  private final WebApplicationContextRunner runner =
      new WebApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(KeycloakSecurityAutoConfiguration.class))
          .withUserConfiguration(WebApp.class)
          .withPropertyValues(
              "codehunters.security.url=" + keycloak.url(),
              "codehunters.security.allow-insecure-http=true",
              "codehunters.security.realm=" + FakeKeycloak.REALM,
              "codehunters.security.audiences[0]=" + FakeKeycloak.CLIENT_ID);

  @AfterEach
  void tearDown() {
    keycloak.close();
  }

  @Test
  void should_set_no_store_when_the_chain_answers_200() {
    var response = perform(bearer(get("/api/data"), keycloak.token()));

    assertThat(response.getStatus()).isEqualTo(200);
    assertThat(response.getHeaders(HttpHeaders.CACHE_CONTROL)).containsExactly("no-store");
  }

  @Test
  void should_set_no_store_when_the_sdk_answers_401() {
    var response = perform(get("/api/data"));

    assertThat(response.getStatus()).isEqualTo(401);
    assertThat(response.getHeaders(HttpHeaders.CACHE_CONTROL)).containsExactly("no-store");
  }

  @Test
  void should_set_no_store_when_the_sdk_answers_403() {
    var response = perform(bearer(get("/api/admin"), keycloak.token()));

    assertThat(response.getStatus()).isEqualTo(403);
    assertThat(response.getHeaders(HttpHeaders.CACHE_CONTROL)).containsExactly("no-store");
  }

  private MockHttpServletResponse perform(MockHttpServletRequestBuilder request) {
    var responses = new MockHttpServletResponse[1];
    runner.run(
        context -> responses[0] = mockMvc(context).perform(request).andReturn().getResponse());
    return responses[0];
  }

  // MockMvc does not pick up servlet registrations, so they are added the way the container would.
  private static org.springframework.test.web.servlet.MockMvc mockMvc(
      WebApplicationContext context) {
    return MockMvcBuilders.webAppContextSetup(context)
        .addFilters(registeredFilters(context))
        .apply(springSecurity())
        .build();
  }

  private static Filter[] registeredFilters(WebApplicationContext context) {
    List<Filter> filters =
        context.getBeansOfType(FilterRegistrationBean.class).values().stream()
            .map(registration -> (Filter) registration.getFilter())
            .toList();
    return filters.toArray(Filter[]::new);
  }

  private static MockHttpServletRequestBuilder bearer(
      MockHttpServletRequestBuilder request, String token) {
    return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
  }

  @Configuration(proxyBeanMethods = false)
  @EnableWebMvc
  @Import(TestController.class)
  static class WebApp {}

  @RestController
  static class TestController {

    @GetMapping("/api/data")
    String data() {
      return "data";
    }

    @GetMapping("/api/admin")
    @PreAuthorize("hasRole('ADMIN')")
    String admin() {
      return "admin";
    }
  }
}
