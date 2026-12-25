package io.codehunters.security.testing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.function.Executable;

/**
 * The organization case set every service runs against one of its own endpoints, over a real
 * socket. The endpoint must bind the active organization ({@code @ActiveOrganization
 * OrganizationContext}); the cases then check that the service answers exactly:
 *
 * <ol>
 *   <li>200 to a user of {@link TestTokens#ACME} selecting it (positive control);
 *   <li>200 to a machine client of {@link TestTokens#ACME} selecting it (positive control);
 *   <li>401 without a token;
 *   <li>403 without {@code X-Tenant-Id};
 *   <li>403 when {@code X-Tenant-Id} names {@link TestTokens#GLOBEX}, which the token does not
 *       grant, and the body does not echo it;
 *   <li>403 when a machine client selects {@link TestTokens#GLOBEX};
 *   <li>403 when the token has no organization claim;
 *   <li>403 when the claim lists aliases only, without ids;
 *   <li>403 when the selected organization's entry has no id.
 * </ol>
 *
 * <p>Every response must also carry {@code Cache-Control: no-store}. The positive controls come
 * first: a set whose controls fail says the endpoint or the realm wiring is wrong, not that the
 * service is safe. Failure messages name the case and the statuses, never the token.
 *
 * <p>In a {@code @SpringBootTest(webEnvironment = RANDOM_PORT)} pointed at a {@link TestRealm}:
 *
 * <pre>{@code
 * @TestFactory
 * Stream<DynamicTest> organizationNegatives() {
 *   return OrganizationNegativeCases.forEndpoint(baseUri(), "/whoami", REALM);
 * }
 * }</pre>
 *
 * <p>In Kotlin:
 *
 * <pre>{@code
 * @TestFactory
 * fun organizationNegatives(): Stream<DynamicTest> =
 *     OrganizationNegativeCases.forEndpoint(baseUri(), "/whoami", REALM)
 * }</pre>
 */
public final class OrganizationNegativeCases {

  /** Header that selects the active organization. */
  public static final String TENANT_HEADER = "X-Tenant-Id";

  /** Client id of the machine tokens the cases send. */
  public static final String MACHINE_CLIENT = "machine-acme";

  private static final String NO_STORE = "no-store";
  private static final Duration TIMEOUT = Duration.ofSeconds(10);
  private static final HttpClient CLIENT =
      HttpClient.newBuilder()
          .version(HttpClient.Version.HTTP_1_1)
          .followRedirects(HttpClient.Redirect.NEVER)
          .connectTimeout(TIMEOUT)
          .build();

  private OrganizationNegativeCases() {}

  /**
   * The nine cases against {@code path} of the service at {@code baseUri}.
   *
   * @param baseUri the service's base URI, e.g. {@code http://127.0.0.1:<port>}
   * @param path the endpoint path, starting with {@code /}
   * @param realm the realm the service accepts tokens from
   * @return one {@link DynamicTest} per case, positive controls first
   */
  public static Stream<DynamicTest> forEndpoint(URI baseUri, String path, TestRealm realm) {
    var target = Objects.requireNonNull(baseUri, "baseUri").resolve(Objects.requireNonNull(path));
    var tokens = Objects.requireNonNull(realm, "realm").tokens();
    String acme = TestTokens.ACME;
    String globex = TestTokens.GLOBEX;
    return Stream.of(
        dynamicTest(
            "should_answer_200_when_user_selects_own_organization",
            check(target, tokens.user(acme), acme, 200)),
        dynamicTest(
            "should_answer_200_when_machine_client_selects_own_organization",
            check(target, tokens.machine(MACHINE_CLIENT, acme), acme, 200)),
        dynamicTest("should_answer_401_when_no_token_is_sent", check(target, null, acme, 401)),
        dynamicTest(
            "should_answer_403_when_x_tenant_id_is_missing",
            check(target, tokens.user(acme), null, 403)),
        dynamicTest(
            "should_answer_403_without_echoing_it_when_organization_is_foreign",
            check(target, tokens.user(acme), globex, 403)),
        dynamicTest(
            "should_answer_403_when_machine_client_selects_foreign_organization",
            check(target, tokens.machine(MACHINE_CLIENT, acme), globex, 403)),
        dynamicTest(
            "should_answer_403_when_token_has_no_organization_claim",
            check(target, tokens.withoutOrganizationClaim(), acme, 403)),
        dynamicTest(
            "should_answer_403_when_token_lists_aliases_only",
            check(target, tokens.aliasesOnly(acme), acme, 403)),
        dynamicTest(
            "should_answer_403_when_selected_organization_has_no_id",
            check(target, tokens.withoutIdFor(acme), acme, 403)));
  }

  private static Executable check(URI target, String token, String tenant, int expected) {
    return () -> {
      String caseName = "GET " + target.getPath() + caller(token, tenant);
      HttpResponse<String> response = send(request(target, token, tenant));
      assertEquals(
          expected,
          response.statusCode(),
          () -> caseName + ": expected status " + expected + ", got " + response.statusCode());
      assertNoStore(caseName, response.headers().allValues("Cache-Control"));
      assertNotEchoed(caseName, response.body(), tenant);
    };
  }

  private static HttpRequest request(URI target, String token, String tenant) {
    var request = HttpRequest.newBuilder(target).timeout(TIMEOUT).GET();
    if (token != null) {
      request.header("Authorization", "Bearer " + token);
    }
    if (tenant != null) {
      request.header(TENANT_HEADER, tenant);
    }
    return request.build();
  }

  private static HttpResponse<String> send(HttpRequest request)
      throws IOException, InterruptedException {
    return CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
  }

  private static void assertNoStore(String caseName, List<String> values) {
    boolean noStore =
        values.stream()
            .flatMap(value -> Arrays.stream(value.split(",")))
            .anyMatch(directive -> NO_STORE.equalsIgnoreCase(directive.trim()));
    assertTrue(noStore, () -> caseName + ": Cache-Control " + values + " lacks " + NO_STORE);
  }

  private static void assertNotEchoed(String caseName, String body, String tenant) {
    if (TestTokens.GLOBEX.equals(tenant)) {
      assertFalse(
          body.contains(tenant), () -> caseName + ": the response body echoes the organization");
    }
  }

  private static String caller(String token, String tenant) {
    String who = token == null ? " without a token" : " with a token";
    return tenant == null ? who + " and no " + TENANT_HEADER : who + " selecting " + tenant;
  }
}
