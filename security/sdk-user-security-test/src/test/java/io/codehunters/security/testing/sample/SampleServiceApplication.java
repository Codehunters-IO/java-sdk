package io.codehunters.security.testing.sample;

import io.codehunters.security.organization.ActiveOrganization;
import io.codehunters.security.organization.OrganizationContext;
import java.time.Duration;
import java.util.Map;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * A service secured by {@code sdk-user-security}, with one compliant endpoint and two broken ones
 * the self-test uses to prove the case set fails when it should.
 */
@SpringBootApplication
public class SampleServiceApplication {

  /** Endpoints of the sample service. */
  @RestController
  static class SampleController {

    /** Compliant: binds the organization the caller selected and was granted. */
    @GetMapping("/whoami")
    Map<String, Object> whoami(@ActiveOrganization OrganizationContext organization) {
      return Map.of("id", organization.id(), "roles", organization.roles());
    }

    /** Permissive: authenticated, but never looks at the organization. */
    @GetMapping("/open")
    Map<String, String> open() {
      return Map.of("organization", "ignored");
    }

    /** Binds the organization, then lets the answer be cached. */
    @GetMapping("/cached")
    ResponseEntity<Map<String, String>> cached(
        @ActiveOrganization OrganizationContext organization) {
      return ResponseEntity.ok()
          .cacheControl(CacheControl.maxAge(Duration.ofMinutes(1)))
          .body(Map.of("id", organization.id()));
    }
  }
}
