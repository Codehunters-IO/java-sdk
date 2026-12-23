# sdk-user-security-test

Test-time harness for services secured by `sdk-user-security`: an in-process realm that signs user
and machine tokens, and the organization case set every service runs against its own endpoint in
one line. It proves the service answers a foreign `X-Tenant-Id` with 403, refuses tokens without
organization ids, and marks every response `Cache-Control: no-store`.

```kotlin
testImplementation("io.codehunters:sdk-user-security-test")
```

The version comes from `sdk-bom`. This is a test library: never put it on the main classpath. Its
signing key is generated in memory for each run and never written, so a token it mints is worthless
outside the test that started the realm.

The harness has no Spring dependency: JUnit 5 dynamic tests, the JDK `HttpClient` and
`nimbus-jose-jwt`. It calls the service over a real socket, so the service's whole filter chain runs.

## Usage

Start a `TestRealm`, point the service at it, and return the cases from a `@TestFactory`:

```java
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class OrganizationSecurityTest {

  static final TestRealm REALM = TestRealm.start("platform", "platform-api");

  @LocalServerPort int port;

  @DynamicPropertySource
  static void realm(DynamicPropertyRegistry registry) {
    REALM.properties().forEach((key, value) -> registry.add(key, () -> value));
  }

  @AfterAll
  static void stopRealm() {
    REALM.close();
  }

  @TestFactory
  Stream<DynamicTest> organizationNegatives() {
    return OrganizationNegativeCases.forEndpoint(
        URI.create("http://127.0.0.1:" + port), "/whoami", REALM);
  }
}
```

Kotlin:

```kotlin
@TestFactory
fun organizationNegatives(): Stream<DynamicTest> =
    OrganizationNegativeCases.forEndpoint(URI.create("http://127.0.0.1:$port"), "/whoami", REALM)
```

The endpoint must bind the active organization (`@ActiveOrganization OrganizationContext`) and
answer 200 to a granted caller. Pick a cheap read endpoint, or a test-only one.

## Service properties

`TestRealm.properties()` sets `codehunters.security.url`, `.realm`, `.allow-insecure-http=true` and
`.audiences[0]` (the audience given to `TestRealm.start`). The service keeps its own:

| Property | Value |
|---|---|
| `codehunters.security.audiences` | the service's client id; the realm's audience must be one of them |
| `codehunters.security.organization.require-id` | `true` (the default); the id-less cases expect 403 |
| `codehunters.security.organization.role-client` | the client whose roles organization entries carry, if any |

## Cases

Run in this order. Each one also asserts that the response carries `Cache-Control: no-store`.

| # | Case | Request | Expected |
|---|---|---|---|
| 1 | `should_answer_200_when_user_selects_own_organization` | user of `acme`, `X-Tenant-Id: acme` | 200 |
| 2 | `should_answer_200_when_machine_client_selects_own_organization` | machine client of `acme`, `X-Tenant-Id: acme` | 200 |
| 3 | `should_answer_401_when_no_token_is_sent` | no token | 401 |
| 4 | `should_answer_403_when_x_tenant_id_is_missing` | user of `acme`, no header | 403 |
| 5 | `should_answer_403_without_echoing_it_when_organization_is_foreign` | user of `acme`, `X-Tenant-Id: globex` | 403, body without `globex` |
| 6 | `should_answer_403_when_machine_client_selects_foreign_organization` | machine client of `acme`, `X-Tenant-Id: globex` | 403 |
| 7 | `should_answer_403_when_token_has_no_organization_claim` | no `organization` claim | 403 |
| 8 | `should_answer_403_when_token_lists_aliases_only` | `organization: ["acme"]` | 403 |
| 9 | `should_answer_403_when_selected_organization_has_no_id` | `acme` entry without `id` | 403 |

The positive controls come first: when they fail, the endpoint or the realm wiring is wrong and the
negative results mean nothing. Statuses are exact, not "any 4xx". Failure messages name the case
and the statuses, never the token.

The module's own self-test runs the set against a compliant endpoint (all pass), an endpoint that
ignores the organization (the organization cases fail) and one that lets its answer be cached (the
no-store check fails), so the set cannot pass vacuously.

## Tokens

`realm.tokens()` mints the shapes on their own, for tests of your own:

| Method | Token |
|---|---|
| `user(alias)` | user granted `alias` with its id (`{"acme":{"id":ACME_ID}}`) |
| `machine(clientId, alias)` | `sub = service-account-<clientId>`, `azp = clientId`, `alias` with its id |
| `withoutOrganizationClaim()` | valid user, no `organization` claim |
| `aliasesOnly(aliases...)` | Keycloak's default array of aliases, no ids |
| `withoutIdFor(alias)` | `acme` and `globex` with ids, except `alias`, whose entry is empty |

Every token carries `iss`, `aud`, `sub`, `iat`, `exp` (+300 s) and `typ=Bearer`. Organizations are
synthetic: `TestTokens.ACME`/`ACME_ID` and `TestTokens.GLOBEX`/`GLOBEX_ID`; any other alias gets a
stable id from `TestTokens.idOf(alias)`.
