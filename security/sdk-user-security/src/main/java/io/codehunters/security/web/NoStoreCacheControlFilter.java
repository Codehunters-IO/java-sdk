package io.codehunters.security.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Marks every response {@code Cache-Control: no-store}. Responses of a secured service carry
 * organization data, so no browser, edge or proxy may keep a copy, even when one of them is
 * misconfigured.
 *
 * <p>The header is set before the rest of the chain runs, so it is also present on the 401 and 403
 * answers of the security chain. Spring Security's cache-control writer backs off when the header
 * is already present, so the response carries a single value. A handler that sets its own {@code
 * Cache-Control} replaces it deliberately.
 */
public final class NoStoreCacheControlFilter extends OncePerRequestFilter {

  /** Value written to the {@code Cache-Control} header. */
  public static final String NO_STORE = "no-store";

  /** Creates the filter. */
  public NoStoreCacheControlFilter() {}

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    response.setHeader(HttpHeaders.CACHE_CONTROL, NO_STORE);
    chain.doFilter(request, response);
  }
}
