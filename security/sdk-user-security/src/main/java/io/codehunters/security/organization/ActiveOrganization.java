package io.codehunters.security.organization;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a controller method parameter of type {@link OrganizationContext} to be resolved with the
 * organization the request acts for. The request is denied with 403 when the selector header is
 * absent or names an organization the verified token does not grant. Endpoints without this
 * parameter are not affected.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface ActiveOrganization {}
