/**
 * Test-time harness for services secured by {@code sdk-user-security}: {@link
 * io.codehunters.security.testing.TestRealm} serves a JWK set in-process and signs tokens with a
 * key that exists only for the run, {@link io.codehunters.security.testing.TestTokens} mints every
 * token shape the organization rules distinguish, and {@link
 * io.codehunters.security.testing.OrganizationNegativeCases} runs the whole negative case set
 * against one endpoint of the service over a real socket. Failure messages name the case and the
 * statuses, never a token.
 */
package io.codehunters.security.testing;
