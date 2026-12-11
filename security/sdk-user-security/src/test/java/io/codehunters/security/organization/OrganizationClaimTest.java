package io.codehunters.security.organization;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class OrganizationClaimTest {

  private static final String ACME_ID = "6f1c2a8e-0000-4000-8000-00000000a001";
  private static final String ORG_CLIENT = "sentinel-org";

  @Test
  void should_return_alias_only_memberships_when_claim_is_an_alias_array() {
    List<OrganizationMembership> memberships = OrganizationClaim.parse(List.of("acme", "globex"));

    assertThat(memberships)
        .containsExactly(
            OrganizationMembership.aliasOnly("acme"), OrganizationMembership.aliasOnly("globex"));
    assertThat(memberships.getFirst().id()).isNull();
  }

  @Test
  void should_return_membership_with_id_when_claim_is_an_alias_keyed_map() {
    List<OrganizationMembership> memberships =
        OrganizationClaim.parse(Map.of("acme", Map.of("id", ACME_ID)));

    assertThat(memberships).singleElement().satisfies(this::isAcmeWithId);
  }

  @Test
  void should_return_single_membership_when_claim_is_a_bare_string() {
    assertThat(OrganizationClaim.parse("acme"))
        .containsExactly(OrganizationMembership.aliasOnly("acme"));
  }

  @Test
  void should_return_no_membership_when_claim_is_null_or_a_number() {
    assertThat(OrganizationClaim.parse(null)).isEmpty();
    assertThat(OrganizationClaim.parse(42)).isEmpty();
  }

  @Test
  void should_skip_blank_or_non_string_aliases_when_claim_is_malformed() {
    assertThat(OrganizationClaim.parse(List.of("acme", " ", 7)))
        .containsExactly(OrganizationMembership.aliasOnly("acme"));
    assertThat(OrganizationClaim.parse(Map.of("", Map.of("id", ACME_ID), 3, Map.of()))).isEmpty();
    assertThat(OrganizationClaim.parse(" ")).isEmpty();
  }

  @Test
  void should_keep_alias_without_id_when_map_entry_is_not_an_object_or_id_is_blank() {
    assertThat(OrganizationClaim.parse(Map.of("acme", "x", "globex", Map.of("id", " "))))
        .containsExactlyInAnyOrder(
            OrganizationMembership.aliasOnly("acme"), OrganizationMembership.aliasOnly("globex"));
  }

  @Test
  void should_read_org_roles_only_from_the_entry_resource_access_of_the_role_client() {
    Map<String, Object> entry =
        Map.of(
            "id",
            ACME_ID,
            "realm_access",
            Map.of("roles", List.of("realm-admin")),
            "resource_access",
            Map.of(
                ORG_CLIENT,
                Map.of("roles", List.of("org-admin", 5)),
                "other",
                Map.of("roles", List.of("other-admin"))));

    OrganizationMembership membership = OrganizationClaim.parse(Map.of("acme", entry)).getFirst();

    assertThat(membership.roles(ORG_CLIENT)).containsExactly("org-admin");
    assertThat(membership.roles("unknown")).isEmpty();
  }

  @Test
  void should_ignore_malformed_resource_access_when_entry_carries_one() {
    Map<String, Object> entry =
        Map.of(
            "resource_access",
            Map.of(ORG_CLIENT, Map.of("roles", "org-admin"), "flat", "not-a-holder", 9, Map.of()));

    OrganizationMembership membership = OrganizationMembership.of("acme", entry);

    assertThat(membership.roles(ORG_CLIENT)).isEmpty();
    assertThat(membership.clientRoles()).containsOnlyKeys(ORG_CLIENT);
    assertThat(OrganizationMembership.of("acme", Map.of("resource_access", "x")).clientRoles())
        .isEmpty();
  }

  @Test
  void should_return_no_roles_when_role_client_is_blank() {
    OrganizationMembership membership =
        OrganizationMembership.of(
            "acme", Map.of("resource_access", Map.of("", Map.of("roles", List.of("org-admin")))));

    assertThat(membership.roles("")).isEmpty();
    assertThat(membership.roles(null)).isEmpty();
  }

  @Test
  void should_match_selector_against_alias_or_id_when_matching() {
    OrganizationMembership membership = OrganizationMembership.of("acme", Map.of("id", ACME_ID));

    assertThat(membership.matches("acme")).isTrue();
    assertThat(membership.matches(ACME_ID)).isTrue();
    assertThat(membership.matches("ACME")).isFalse();
    assertThat(OrganizationMembership.aliasOnly("acme").matches("globex")).isFalse();
  }

  @Test
  void should_render_context_without_roles_detail_when_to_string_is_called() {
    OrganizationContext context = new OrganizationContext(ACME_ID, "acme", Set.of("org-admin"));

    assertThat(context.toString()).isEqualTo("OrganizationContext[id=" + ACME_ID + ", alias=acme]");
    assertThat(context.roles()).containsExactly("org-admin");
  }

  @Test
  void should_carry_stable_code_when_access_denied_factories_are_used() {
    assertThat(OrganizationAccessDeniedException.required().code())
        .isEqualTo("ORGANIZATION_REQUIRED");
    assertThat(OrganizationAccessDeniedException.notGranted().code())
        .isEqualTo("ORGANIZATION_NOT_GRANTED");
    assertThat(OrganizationAccessDeniedException.idMissing())
        .isInstanceOf(AccessDeniedException.class)
        .hasMessageNotContaining("acme")
        .extracting(OrganizationAccessDeniedException::code)
        .isEqualTo("ORGANIZATION_ID_MISSING");
  }

  private void isAcmeWithId(OrganizationMembership membership) {
    assertThat(membership.alias()).isEqualTo("acme");
    assertThat(membership.id()).isEqualTo(ACME_ID);
    assertThat(membership.clientRoles()).isEmpty();
  }
}
