package io.codehunters.security.mvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import io.codehunters.security.organization.ActiveOrganization;
import io.codehunters.security.organization.OrganizationContext;
import io.codehunters.security.organization.OrganizationContextResolver;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;

class ActiveOrganizationArgumentResolverTest {

  private OrganizationContextResolver organizations;
  private ActiveOrganizationArgumentResolver resolver;

  @BeforeEach
  void setUp() {
    organizations = mock(OrganizationContextResolver.class);
    resolver = new ActiveOrganizationArgumentResolver(organizations);
  }

  @Test
  void should_support_parameter_when_declared_as_active_organization() throws Exception {
    assertThat(resolver.supportsParameter(parameter("active", OrganizationContext.class))).isTrue();
  }

  @Test
  void should_support_parameter_when_organization_context_has_no_annotation() throws Exception {
    assertThat(resolver.supportsParameter(parameter("plain", OrganizationContext.class))).isTrue();
  }

  @Test
  void should_support_parameter_when_organization_context_is_optional() throws Exception {
    assertThat(resolver.supportsParameter(parameter("optional", Optional.class))).isTrue();
  }

  @Test
  void should_not_support_parameter_when_type_is_unrelated() throws Exception {
    assertThat(resolver.supportsParameter(parameter("unrelated", String.class))).isFalse();
  }

  @Test
  void should_fail_without_resolving_when_parameter_has_no_annotation() throws Exception {
    MethodParameter parameter = parameter("plain", OrganizationContext.class);

    assertThatThrownBy(() -> resolve(parameter)).isInstanceOf(IllegalStateException.class);
    verifyNoInteractions(organizations);
  }

  @Test
  void should_fail_without_resolving_when_parameter_is_optional() throws Exception {
    MethodParameter parameter = parameter("annotatedOptional", Optional.class);

    assertThatThrownBy(() -> resolve(parameter)).isInstanceOf(IllegalStateException.class);
    verifyNoInteractions(organizations);
  }

  private Object resolve(MethodParameter parameter) {
    return resolver.resolveArgument(
        parameter, null, new ServletWebRequest(new MockHttpServletRequest()), null);
  }

  private static MethodParameter parameter(String method, Class<?> type)
      throws NoSuchMethodException {
    return MethodParameter.forExecutable(Shapes.class.getDeclaredMethod(method, type), 0);
  }

  @SuppressWarnings("unused")
  private static final class Shapes {

    void active(@ActiveOrganization OrganizationContext organization) {}

    void plain(OrganizationContext organization) {}

    void optional(Optional<OrganizationContext> organization) {}

    void annotatedOptional(@ActiveOrganization Optional<OrganizationContext> organization) {}

    void unrelated(String value) {}
  }
}
