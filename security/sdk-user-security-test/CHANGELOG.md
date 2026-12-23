# Changelog — sdk-user-security-test

## 1.0.0

### Added
- `TestRealm`: in-process stand-in for a Keycloak realm. Serves its JWK set on `127.0.0.1` at a
  random port, signs RS256 tokens with a key generated in memory per run, and returns the
  `codehunters.security.*` properties that point a service at it.
- `TestTokens`: user, machine-client, no-claim, aliases-only and id-less tokens over the synthetic
  organizations `acme` and `globex`.
- `OrganizationNegativeCases.forEndpoint(baseUri, path, realm)`: nine dynamic tests over a real
  socket. Two positive controls, then exact 401 and 403 statuses for a missing token, a missing
  `X-Tenant-Id`, a foreign organization (not echoed in the body), a machine client's foreign
  organization, no claim, aliases only and an id-less entry; `Cache-Control: no-store` on every
  response.
