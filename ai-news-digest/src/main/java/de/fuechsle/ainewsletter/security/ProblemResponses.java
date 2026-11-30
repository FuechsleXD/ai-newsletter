package de.fuechsle.ainewsletter.security;

import de.fuechsle.ainewsletter.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import tools.jackson.databind.json.JsonMapper;

/**
 * 401 and 403 from the security filter chain, where the {@code GlobalExceptionHandler} does not
 * reach: the same RFC 9457 form with {@code instance} and {@code traceId} (docs/05-api.md). The
 * {@code WWW-Authenticate} header comes from Spring Security; the reason of a rejected token stays
 * in the header and is not repeated in the body.
 */
final class ProblemResponses {

  private static final JsonMapper JSON = new JsonMapper();

  private ProblemResponses() {}

  static AuthenticationEntryPoint unauthorized() {
    BearerTokenAuthenticationEntryPoint header = new BearerTokenAuthenticationEntryPoint();
    return (request, response, e) -> {
      header.commence(request, response, e);
      write(
          request,
          response,
          HttpStatus.UNAUTHORIZED,
          "Nicht angemeldet",
          "Für diese Anfrage ist ein gültiges Access Token nötig");
    };
  }

  static AccessDeniedHandler forbidden() {
    return (request, response, e) ->
        write(
            request,
            response,
            HttpStatus.FORBIDDEN,
            "Keine Berechtigung",
            "Die Rolle reicht für diese Anfrage nicht aus");
  }

  private static void write(
      HttpServletRequest request,
      HttpServletResponse response,
      HttpStatus status,
      String title,
      String detail)
      throws IOException {
    Map<String, Object> problem = new LinkedHashMap<>();
    problem.put("type", "about:blank");
    problem.put("title", title);
    problem.put("status", status.value());
    problem.put("detail", detail);
    problem.put("instance", request.getRequestURI());
    String traceId = MDC.get(RequestIdFilter.MDC_KEY);
    if (traceId != null) {
      problem.put("traceId", traceId);
    }
    response.setStatus(status.value());
    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    response.setCharacterEncoding("UTF-8");
    JSON.writeValue(response.getOutputStream(), problem);
  }
}
