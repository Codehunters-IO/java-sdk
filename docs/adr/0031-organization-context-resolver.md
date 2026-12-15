# 0031 — The active organization is resolved in sdk-user-security

- Status: accepted
- Date: 2026-12-07

## Context

Services built on Keycloak Organizations act for one organization per request. The caller names it
with an `X-Tenant-Id` header, which is client-controlled: a gateway passes it through and cannot be
trusted to have checked it. The verified access token carries the organizations the user or client
belongs to in the `organization` claim, which Keycloak 26.7 emits in three shapes: an array of
aliases (default), an object keyed by alias whose entries carry `id` and, with group role mappings,
their own `resource_access` (once "Add organization id" or attributes is on), and a bare alias
string (single-valued mapper). The claim is emitted only when the client requests an
`organization` scope; machine clients get it from a hardcoded-claim mapper.

Keycloak 26.7 also copies organization-group roles into the top-level `realm_access` and
`resource_access` claims, where the SDK turns them into authorities that apply to every
organization.

Every service would otherwise repeat the same check, and a copy that forgets it lets a caller act
for any organization by changing a header.

## Decision

`sdk-user-security` 6.1.0 adds `OrganizationContextResolver`:

- The header is a **selector**, the verified `organization` claim is the **grant**. The claim is
  read from the `Jwt` inside the `KeycloakAuthenticationToken` Spring Security already verified; the
  `Authorization` header is never parsed again.
- The selector must equal, case-sensitively, the **alias or the id** of one granted organization.
  Matching the id as well lets callers switch the header to ids without a release.
- Absent header, ungranted organization, and a grant without id while `require-id` is on (the
  default) throw `OrganizationAccessDeniedException`, an `AccessDeniedException`, so the security
  chain answers 403 (a problem document with `sdk-web`). Codes are stable; messages and logs never
  carry the selector, alias, id or token.
- Resolution is **lazy and once per request**: an `@ActiveOrganization OrganizationContext`
  controller parameter triggers it and the result is cached in a request attribute.
- Org-scoped roles are read only from `organization.<alias>.resource_access.<role-client>.roles` of
  the active organization. Startup fails when `codehunters.security.organization.role-client` is
  also listed in `codehunters.security.role-clients`.
- Configuration lives in a new `OrganizationProperties` record bound from
  `codehunters.security.organization` (`header`, `require-id`, `role-client`).
- Callers persist the organization **id**, never the alias.

## Consequences

- Services get the check by adding one controller parameter; endpoints without it (actuator, public
  catalogs, `/me`) keep working without the header.
- `KeycloakSecurityProperties` keeps its canonical constructor, so the release is a minor one.
- A service `@ControllerAdvice` that catches `AccessDeniedException` or `Exception` broadly turns the
  403 into its own answer; the module README warns about it.
- Clients that do not request an `organization` scope receive 403 on every organization endpoint.
- Non-MVC code (filters, listeners on the request thread) calls `resolve(request)` directly.

## Alternatives considered

- **A servlet filter that rejects requests without a valid header.** Simpler to apply globally, but
  it would deny actuator, public and organization-less endpoints, and every service would have to
  maintain an exclusion list.
- **A new `sdk-organization` module.** The resolver depends on the verified token and the argument
  resolver wiring that already live in `sdk-user-security`; a separate artifact would add a BOM
  entry and a dependency edge for a handful of classes.
- **New components on `KeycloakSecurityProperties`.** Changes its canonical constructor, which 6.0.0
  treated as breaking.
- **Reading org roles from the top-level `resource_access`.** Keycloak merges every organization's
  group roles there, so a role granted in one organization would apply in all of them.
