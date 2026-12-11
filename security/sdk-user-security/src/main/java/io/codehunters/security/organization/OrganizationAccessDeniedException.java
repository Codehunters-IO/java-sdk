package io.codehunters.security.organization;

import org.springframework.security.access.AccessDeniedException;

/**
 * The request may not act for an organization. Extends {@link AccessDeniedException} so Spring
 * Security answers 403 (a problem document with sdk-web). Messages are fixed sentences: they never
 * carry the requested organization or token values.
 */
public class OrganizationAccessDeniedException extends AccessDeniedException {

  /** No organization was selected. */
  public static final String REQUIRED = "ORGANIZATION_REQUIRED";

  /** The verified token does not grant the selected organization. */
  public static final String NOT_GRANTED = "ORGANIZATION_NOT_GRANTED";

  /** The token grants the organization but carries no id for it. */
  public static final String ID_MISSING = "ORGANIZATION_ID_MISSING";

  private static final long serialVersionUID = 1L;

  private final String code;

  private OrganizationAccessDeniedException(String code, String message) {
    super(message);
    this.code = code;
  }

  /**
   * No organization selector on the request.
   *
   * @return the exception, code {@value #REQUIRED}
   */
  public static OrganizationAccessDeniedException required() {
    return new OrganizationAccessDeniedException(
        REQUIRED, "The request does not select an organization");
  }

  /**
   * The selected organization is not in the verified token.
   *
   * @return the exception, code {@value #NOT_GRANTED}
   */
  public static OrganizationAccessDeniedException notGranted() {
    return new OrganizationAccessDeniedException(
        NOT_GRANTED, "The token does not grant the selected organization");
  }

  /**
   * The token grants the organization without its id.
   *
   * @return the exception, code {@value #ID_MISSING}
   */
  public static OrganizationAccessDeniedException idMissing() {
    return new OrganizationAccessDeniedException(
        ID_MISSING, "The token does not carry the id of the selected organization");
  }

  /**
   * Stable code of the denial reason.
   *
   * @return one of {@value #REQUIRED}, {@value #NOT_GRANTED}, {@value #ID_MISSING}
   */
  public String code() {
    return code;
  }
}
