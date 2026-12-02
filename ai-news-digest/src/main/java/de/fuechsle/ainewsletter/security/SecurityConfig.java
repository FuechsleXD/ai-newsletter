package de.fuechsle.ainewsletter.security;

import de.fuechsle.ainewsletter.config.NewsDigestProperties;
import java.util.Arrays;
import org.springframework.boot.actuate.info.InfoEndpoint;
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;
import org.springframework.boot.security.autoconfigure.actuate.web.servlet.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.security.web.header.writers.frameoptions.XFrameOptionsHeaderWriter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * Security of the app (docs/06-security.md, ADR-009). Default deny: only the rules below open a
 * path.
 *
 * <ul>
 *   <li>{@code /api/**}: Bearer token of Keycloak (stateless, no CSRF because there are no
 *       cookies); reading for {@code VIEWER} and {@code ADMIN}, changing only for {@code ADMIN}.
 *       The controllers check the same again ({@link ViewerOrAdmin}, {@link AdminOnly})
 *   <li>Actuator: only {@code health} and {@code info}, on the internal management port
 *   <li>Profile {@code dev}: {@code /dev/**}, Swagger UI and the OpenAPI description without login
 *   <li>Engine REST API and engine UI: own chains in {@link EngineSecurityConfig} (run first)
 *   <li>Everything else is denied
 * </ul>
 *
 * The signing keys are fetched on the first token, so the app also starts while Keycloak is down;
 * requests are then rejected with 401.
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
public class SecurityConfig {

  /** The HTML mail is shown in a frame of the UI and has its own policy (RunController). */
  static final String MAIL_PREVIEW = "/api/v1/runs/*/mail-preview";

  static final String API_POLICY = "default-src 'none'; frame-ancestors 'none'";

  @Bean
  @Order(Ordered.LOWEST_PRECEDENCE)
  SecurityFilterChain securityFilterChain(HttpSecurity http, Environment environment)
      throws Exception {
    boolean dev = Arrays.asList(environment.getActiveProfiles()).contains("dev");
    RequestMatcher mailPreview = PathPatternRequestMatcher.pathPattern(MAIL_PREVIEW);
    http.sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .csrf(AbstractHttpConfigurer::disable)
        .formLogin(AbstractHttpConfigurer::disable)
        .httpBasic(AbstractHttpConfigurer::disable)
        .authorizeHttpRequests(requests -> {
          requests
              .requestMatchers(EndpointRequest.to(HealthEndpoint.class, InfoEndpoint.class))
              .permitAll()
              .requestMatchers("/error")
              .permitAll();
          if (dev) {
            requests
                .requestMatchers("/dev/**", "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**")
                .permitAll();
          }
          requests
              .requestMatchers(HttpMethod.GET, "/api/**")
              .hasAnyRole(Roles.VIEWER, Roles.ADMIN)
              .requestMatchers("/api/**")
              .hasRole(Roles.ADMIN)
              .anyRequest()
              .denyAll();
        })
        .oauth2ResourceServer(server ->
            server
                .jwt(jwt -> jwt.jwtAuthenticationConverter(KeycloakJwt.authentication()))
                .authenticationEntryPoint(ProblemResponses.unauthorized())
                .accessDeniedHandler(ProblemResponses.forbidden()))
        .exceptionHandling(exceptions ->
            exceptions
                .authenticationEntryPoint(ProblemResponses.unauthorized())
                .accessDeniedHandler(ProblemResponses.forbidden()))
        .headers(headers ->
            headers
                .frameOptions(frame -> frame.disable())
                .addHeaderWriter(
                    new DelegatingRequestMatcherHeaderWriter(
                        new NegatedRequestMatcher(mailPreview),
                        new StaticHeadersWriter("Content-Security-Policy", API_POLICY)))
                .addHeaderWriter(
                    new DelegatingRequestMatcherHeaderWriter(
                        new NegatedRequestMatcher(mailPreview),
                        new XFrameOptionsHeaderWriter(
                            XFrameOptionsHeaderWriter.XFrameOptionsMode.DENY)))
                .addHeaderWriter(
                    new DelegatingRequestMatcherHeaderWriter(
                        mailPreview,
                        new XFrameOptionsHeaderWriter(
                            XFrameOptionsHeaderWriter.XFrameOptionsMode.SAMEORIGIN))));
    return http.build();
  }

  /** Keys of the realm with RS256 only, and the checks of {@link KeycloakJwt}. */
  @Bean
  JwtDecoder jwtDecoder(NewsDigestProperties properties) {
    NimbusJwtDecoder decoder =
        NimbusJwtDecoder.withJwkSetUri(properties.auth().effectiveJwkSetUri())
            .jwsAlgorithm(SignatureAlgorithm.RS256)
            .build();
    decoder.setJwtValidator(KeycloakJwt.validator(properties.auth()));
    return decoder;
  }
}
