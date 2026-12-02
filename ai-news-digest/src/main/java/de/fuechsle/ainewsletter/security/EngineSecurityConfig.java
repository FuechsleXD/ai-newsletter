package de.fuechsle.ainewsletter.security;

import org.cibseven.bpm.engine.rest.security.auth.ProcessEngineAuthenticationFilter;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Security of the engine UI (roadmap 25, ADR-010, docs/06-security.md).
 *
 * <ul>
 *   <li>{@code /engine-rest/**}: the engine REST API, only with a Keycloak access token of an
 *       {@code ADMIN}. The CIB seven web client sends the token of the signed-in user ({@code
 *       accessTokenToEngineRest}); {@link EngineAuthenticationProvider} hands user and groups to
 *       the engine, whose authorization checks are on
 *   <li>{@code /bpm/**}: the web client. It signs in itself at Keycloak (confidential client {@code
 *       newsdigest-bpm}) and checks its own session token on every service call; all data comes
 *       from the engine REST API. The classic CIB seven webapps (with their own login against the
 *       engine's empty user tables) stay closed
 * </ul>
 *
 * Both chains run before the chain of {@link SecurityConfig}, which denies everything else.
 */
@Configuration(proxyBeanMethods = false)
public class EngineSecurityConfig {

  static final String ENGINE_REST = "/engine-rest";
  static final String ENGINE_UI = "/bpm";

  /**
   * Classic webapps (Cockpit, Tasklist, Admin) and their API, delivered by the same starter but not
   * used: they log in against the engine's own (empty) user tables.
   */
  static final String[] LEGACY_PATHS = {ENGINE_UI + "/app/**", ENGINE_UI + "/api/**"};

  @Bean
  @Order(1)
  SecurityFilterChain engineRestSecurityFilterChain(HttpSecurity http) throws Exception {
    http.securityMatcher(ENGINE_REST + "/**")
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .csrf(AbstractHttpConfigurer::disable)
        .formLogin(AbstractHttpConfigurer::disable)
        .httpBasic(AbstractHttpConfigurer::disable)
        .authorizeHttpRequests(requests ->
            requests
                // Only the names of the engines ("default"): the web client asks for them without
                // a user when it starts; CIB seven treats this path as public too
                .requestMatchers(HttpMethod.GET, ENGINE_REST + "/engine")
                .permitAll()
                .anyRequest()
                .hasRole(Roles.ADMIN))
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
            headers.contentSecurityPolicy(
                policy -> policy.policyDirectives(SecurityConfig.API_POLICY)));
    return http.build();
  }

  /**
   * The web client authenticates itself (its own session token, signed with a key known only to
   * this process); Spring Security adds no login here, only the closed legacy paths and headers. No
   * CSRF protection of Spring: the client sends its token in the Authorization header, not as a
   * cookie.
   */
  @Bean
  @Order(2)
  SecurityFilterChain engineUiSecurityFilterChain(HttpSecurity http) throws Exception {
    http.securityMatcher(ENGINE_UI, ENGINE_UI + "/**")
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .csrf(AbstractHttpConfigurer::disable)
        .formLogin(AbstractHttpConfigurer::disable)
        .httpBasic(AbstractHttpConfigurer::disable)
        .authorizeHttpRequests(
            requests -> requests.requestMatchers(LEGACY_PATHS).denyAll().anyRequest().permitAll())
        .exceptionHandling(exceptions ->
            exceptions
                .authenticationEntryPoint(ProblemResponses.unauthorized())
                .accessDeniedHandler(ProblemResponses.forbidden()))
        .headers(headers -> headers.frameOptions(frame -> frame.deny()));
    return http.build();
  }

  /**
   * Sets the engine's current user and groups for each engine REST request and clears them
   * afterwards; runs after the Spring Security filter chain.
   */
  @Bean
  FilterRegistrationBean<ProcessEngineAuthenticationFilter> engineAuthenticationFilter() {
    FilterRegistrationBean<ProcessEngineAuthenticationFilter> registration =
        new FilterRegistrationBean<>(new ProcessEngineAuthenticationFilter());
    registration.setName("engine-rest-authentication");
    registration.addUrlPatterns(ENGINE_REST + "/*");
    registration.addInitParameter(
        ProcessEngineAuthenticationFilter.AUTHENTICATION_PROVIDER_PARAM,
        EngineAuthenticationProvider.class.getName());
    // The REST API lies under /engine-rest (Jersey), not at the root
    registration.addInitParameter(
        ProcessEngineAuthenticationFilter.SERVLET_PATH_PREFIX, ENGINE_REST);
    registration.setOrder(0);
    return registration;
  }
}
