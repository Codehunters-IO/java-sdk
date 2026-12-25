package io.codehunters.security.testing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.codehunters.security.testing.sample.SampleServiceApplication;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.opentest4j.AssertionFailedError;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(
    classes = SampleServiceApplication.class,
    webEnvironment = WebEnvironment.RANDOM_PORT)
class OrganizationNegativeCasesSelfTest {

  private static final TestRealm REALM = TestRealm.start("sentinel", "sentinel-api");

  private static final List<String> CASES =
      List.of(
          "should_answer_200_when_user_selects_own_organization",
          "should_answer_200_when_machine_client_selects_own_organization",
          "should_answer_401_when_no_token_is_sent",
          "should_answer_403_when_x_tenant_id_is_missing",
          "should_answer_403_without_echoing_it_when_organization_is_foreign",
          "should_answer_403_when_machine_client_selects_foreign_organization",
          "should_answer_403_when_token_has_no_organization_claim",
          "should_answer_403_when_token_lists_aliases_only",
          "should_answer_403_when_selected_organization_has_no_id");

  @LocalServerPort private int port;

  @DynamicPropertySource
  static void realm(DynamicPropertyRegistry registry) {
    REALM.properties().forEach((key, value) -> registry.add(key, () -> value));
  }

  @AfterAll
  static void stopRealm() {
    REALM.close();
  }

  // The one line a service writes.
  @TestFactory
  Stream<DynamicTest> organizationNegatives() {
    return OrganizationNegativeCases.forEndpoint(baseUri(), "/whoami", REALM);
  }

  @Test
  void should_run_nine_cases_positive_controls_first_when_built() {
    assertThat(OrganizationNegativeCases.forEndpoint(baseUri(), "/whoami", REALM))
        .extracting(DynamicTest::getDisplayName)
        .containsExactlyElementsOf(CASES);
  }

  @Test
  void should_pass_every_case_when_endpoint_binds_the_active_organization() {
    assertThat(failures("/whoami")).isEmpty();
  }

  @Test
  void should_fail_the_organization_cases_when_endpoint_ignores_the_organization() {
    Map<String, String> failures = failures("/open");

    assertThat(failures)
        .hasSizeGreaterThanOrEqualTo(3)
        .containsKeys(
            "should_answer_403_when_x_tenant_id_is_missing",
            "should_answer_403_without_echoing_it_when_organization_is_foreign",
            "should_answer_403_when_token_lists_aliases_only")
        .doesNotContainKey("should_answer_401_when_no_token_is_sent");
    assertThat(failures.get("should_answer_403_without_echoing_it_when_organization_is_foreign"))
        .contains("expected status 403")
        .contains("<200>");
  }

  @Test
  void should_fail_the_no_store_assertion_when_endpoint_lets_its_answer_be_cached() {
    Map<String, String> failures = failures("/cached");

    assertThat(failures)
        .containsOnlyKeys(
            "should_answer_200_when_user_selects_own_organization",
            "should_answer_200_when_machine_client_selects_own_organization");
    assertThat(failures.values()).allSatisfy(message -> assertThat(message).contains("no-store"));
  }

  @Test
  void should_never_put_a_token_in_a_failure_message() {
    assertThat(failures("/open").values())
        .allSatisfy(message -> assertThat(message).doesNotContain("eyJ"));
  }

  @Test
  void should_reject_missing_arguments_when_building_the_cases() {
    assertThatThrownBy(() -> OrganizationNegativeCases.forEndpoint(null, "/whoami", REALM))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> OrganizationNegativeCases.forEndpoint(baseUri(), null, REALM))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> OrganizationNegativeCases.forEndpoint(baseUri(), "/whoami", null))
        .isInstanceOf(NullPointerException.class);
  }

  private URI baseUri() {
    return URI.create("http://127.0.0.1:" + port);
  }

  private Map<String, String> failures(String path) {
    Map<String, String> failures = new LinkedHashMap<>();
    OrganizationNegativeCases.forEndpoint(baseUri(), path, REALM)
        .forEach(test -> run(test, failures));
    return failures;
  }

  private static void run(DynamicTest test, Map<String, String> failures) {
    try {
      test.getExecutable().execute();
    } catch (AssertionFailedError e) {
      failures.put(test.getDisplayName(), e.getMessage());
    } catch (Throwable e) {
      throw new IllegalStateException(test.getDisplayName() + " did not run", e);
    }
  }
}
