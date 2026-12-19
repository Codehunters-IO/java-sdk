package io.codehunters.security.organization.slice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import io.codehunters.security.organization.OrganizationContext;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * A {@code @WebMvcTest} slice does not load the Keycloak auto-configuration; an {@link
 * OrganizationContext} parameter must still never be data-bound from forged query parameters.
 */
@WebMvcTest(controllers = OrganizationContextWebMvcSliceTest.SliceController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(OrganizationContextWebMvcSliceTest.SliceController.class)
class OrganizationContextWebMvcSliceTest {

  private static final String FORGED_QUERY =
      "?id=6f1c2a8e-0000-4000-8000-00000000b666&alias=victim&roles=org-admin";

  private static final AtomicReference<Object> RECEIVED = new AtomicReference<>();

  @Autowired private MockMvc mvc;

  @BeforeEach
  void resetProbe() {
    RECEIVED.set(null);
  }

  @Test
  void should_fail_closed_when_a_web_mvc_test_slice_receives_forged_query_parameters() {
    Throwable thrown = catchThrowable(() -> mvc.perform(get("/slice/org" + FORGED_QUERY)));

    assertThat(RECEIVED.get()).isNull();
    assertThat(thrown).rootCause().isInstanceOf(IllegalStateException.class);
  }

  @RestController
  static class SliceController {

    @GetMapping("/slice/org")
    String organization(OrganizationContext organization) {
      RECEIVED.set(organization);
      return organization.alias();
    }
  }
}
