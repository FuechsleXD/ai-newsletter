package de.fuechsle.ainewsletter.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.security.access.prepost.PreAuthorize;

/** Reading: {@code VIEWER} or {@code ADMIN}. Put on the controller class; see {@link AdminOnly}. */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@PreAuthorize("hasAnyRole('VIEWER', 'ADMIN')")
public @interface ViewerOrAdmin {}
