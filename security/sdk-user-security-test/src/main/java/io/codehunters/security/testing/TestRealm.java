package io.codehunters.security.testing;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

/**
 * In-process stand-in for a Keycloak realm: publishes a JWK set on {@code 127.0.0.1} at a random
 * port and signs RS256 access tokens with a key generated in memory for this run. The key is never
 * written anywhere, so a token minted here is worthless outside the test that started the realm.
 *
 * <p>Start one per test class, point the service at it with {@link #properties()}, and close it
 * when the class is done:
 *
 * <pre>{@code
 * static final TestRealm REALM = TestRealm.start("sentinel", "sentinel-api");
 *
 * @DynamicPropertySource
 * static void realm(DynamicPropertyRegistry registry) {
 *   REALM.properties().forEach((key, value) -> registry.add(key, () -> value));
 * }
 * }</pre>
 */
public final class TestRealm implements AutoCloseable {

  private static final String JWKS_SUFFIX = "/protocol/openid-connect/certs";
  private static final String PREFIX = "codehunters.security.";

  private final String name;
  private final String audience;
  private final RSAKey signingKey;
  private final HttpServer server;

  private TestRealm(String name, String audience) {
    this.name = requireText(name, "realm");
    this.audience = requireText(audience, "audience");
    this.signingKey = generateKey();
    this.server = createServer();
    server.createContext("/realms/" + name + JWKS_SUFFIX, this::serveJwks);
    server.start();
  }

  /**
   * Starts a realm serving its JWK set.
   *
   * @param realm the realm name, as in {@code codehunters.security.realm}
   * @param audience the {@code aud} every token carries: the service's client id
   * @return the running realm; close it to stop the server
   * @throws IllegalArgumentException when either argument is blank
   */
  public static TestRealm start(String realm, String audience) {
    return new TestRealm(realm, audience);
  }

  /**
   * Base URL of the server, as in {@code codehunters.security.url}.
   *
   * @return {@code http://127.0.0.1:<port>}
   */
  public String url() {
    return "http://127.0.0.1:" + server.getAddress().getPort();
  }

  /**
   * Issuer every token carries.
   *
   * @return {@code <url>/realms/<realm>}
   */
  public String issuer() {
    return url() + "/realms/" + name;
  }

  /**
   * Where the realm publishes its public key.
   *
   * @return the JWK set URI
   */
  public String jwksUri() {
    return issuer() + JWKS_SUFFIX;
  }

  /**
   * The realm name.
   *
   * @return the name given to {@link #start(String, String)}
   */
  public String name() {
    return name;
  }

  /**
   * The audience every token carries.
   *
   * @return the audience given to {@link #start(String, String)}
   */
  public String audience() {
    return audience;
  }

  /**
   * The properties that point {@code sdk-user-security} at this realm and accept its tokens.
   *
   * @return an unmodifiable map of property names to values
   */
  public Map<String, String> properties() {
    return Map.of(
        PREFIX + "url",
        url(),
        PREFIX + "realm",
        name,
        PREFIX + "allow-insecure-http",
        "true",
        PREFIX + "audiences[0]",
        audience);
  }

  /**
   * Token builders bound to this realm.
   *
   * @return builders whose tokens carry this realm's issuer and audience
   */
  public TestTokens tokens() {
    return new TestTokens(this);
  }

  /**
   * Signs claims with the realm key.
   *
   * @param claims the claims, as they should appear in the token
   * @return the compact serialization of the RS256 token
   */
  public String sign(JWTClaimsSet claims) {
    try {
      var header = new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(signingKey.getKeyID()).build();
      var jwt = new SignedJWT(header, claims);
      jwt.sign(new RSASSASigner(signingKey));
      return jwt.serialize();
    } catch (JOSEException e) {
      throw new IllegalStateException("cannot sign a test token", e);
    }
  }

  /** Stops the JWK set server. */
  @Override
  public void close() {
    server.stop(0);
  }

  private void serveJwks(HttpExchange exchange) throws IOException {
    byte[] body = new JWKSet(signingKey.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().add("Content-Type", "application/json");
    exchange.sendResponseHeaders(200, body.length);
    exchange.getResponseBody().write(body);
    exchange.close();
  }

  private static RSAKey generateKey() {
    try {
      return new RSAKeyGenerator(2048).keyID(UUID.randomUUID().toString()).generate();
    } catch (JOSEException e) {
      throw new IllegalStateException("cannot generate the realm key", e);
    }
  }

  private static HttpServer createServer() {
    try {
      return HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    } catch (IOException e) {
      throw new UncheckedIOException("cannot start the realm's JWK set server", e);
    }
  }

  private static String requireText(String value, String name) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
    return value;
  }
}
