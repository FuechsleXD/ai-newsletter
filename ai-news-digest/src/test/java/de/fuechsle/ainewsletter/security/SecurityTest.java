package de.fuechsle.ainewsletter.security;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.fuechsle.ainewsletter.support.ApiTestSupport;
import de.fuechsle.ainewsletter.support.TestTokens;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** The security filter chain with self-signed tokens (docs/10-tests.md, "Security"). */
class SecurityTest extends ApiTestSupport {

  private static final String TOPICS = "/api/v1/topics";

  @Test
  void withoutTokenTheApiAnswers401AsProblem() throws Exception {
    mvc(null)
        .perform(get(TOPICS))
        .andExpect(status().isUnauthorized())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(header().string("WWW-Authenticate", startsWith("Bearer")))
        .andExpect(jsonPath("$.title").value("Nicht angemeldet"))
        .andExpect(jsonPath("$.instance").value(TOPICS))
        .andExpect(jsonPath("$.traceId").isNotEmpty());
  }

  @Test
  void invalidTokensAreRejected() throws Exception {
    Instant now = Instant.now();
    List<String> rejected =
        List.of(
            // Expired longer ago than the tolerance of 30 s
            TestTokens.token(c ->
                c.issueTime(Date.from(now.minusSeconds(600)))
                    .notBeforeTime(Date.from(now.minusSeconds(600)))
                    .expirationTime(Date.from(now.minusSeconds(60)))),
            // Not yet valid
            TestTokens.token(c -> c.notBeforeTime(Date.from(now.plusSeconds(120)))),
            TestTokens.token(c -> c.issuer("http://localhost:8180/realms/other")),
            TestTokens.token(c -> c.audience("account")),
            // An ID token: typ ID and the client as audience
            TestTokens.token(c -> c.claim("typ", "ID")),
            TestTokens.foreignSignature());

    for (String token : rejected) {
      mvc(token).perform(get(TOPICS)).andExpect(status().isUnauthorized());
    }
    mvc("kein.jwt.token").perform(get(TOPICS)).andExpect(status().isUnauthorized());
  }

  @Test
  void expiryWithinTheToleranceIsAccepted() throws Exception {
    String token =
        TestTokens.token(c ->
            c.issueTime(Date.from(Instant.now().minusSeconds(300)))
                .notBeforeTime(Date.from(Instant.now().minusSeconds(300)))
                .expirationTime(Date.from(Instant.now().minusSeconds(10))));

    mvc(token).perform(get(TOPICS)).andExpect(status().isOk());
  }

  @Test
  void viewerReadsButCannotChange() throws Exception {
    mvc(TestTokens.viewer()).perform(get(TOPICS)).andExpect(status().isOk());
    mvc(TestTokens.viewer()).perform(get("/api/v1/budget")).andExpect(status().isOk());

    mvc(TestTokens.viewer())
        .perform(
            put("/api/v1/budget")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"monthlyLimitUsd\": 20, \"warnPercent\": 80}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.title").value("Keine Berechtigung"))
        .andExpect(jsonPath("$.traceId").isNotEmpty());
    mvc(TestTokens.viewer())
        .perform(post("/api/v1/topics/1/runs"))
        .andExpect(status().isForbidden());
  }

  @Test
  void unknownRolesGiveNoRights() throws Exception {
    String token =
        TestTokens.token(
            c -> c.claim("realm_access", Map.of("roles", List.of("offline_access", "admin"))));

    mvc(token).perform(get(TOPICS)).andExpect(status().isForbidden());
  }

  @Test
  void pathsOutsideTheApiAreDenied() throws Exception {
    // Engine, OpenAPI and dev endpoints are not open without profile dev, even for ADMIN
    for (String path :
        List.of(
            "/engine-rest/process-definition",
            "/bpm/app/cockpit/",
            "/v3/api-docs",
            "/swagger-ui/index.html",
            "/dev/runs/1/cancel")) {
      mvc.perform(get(path)).andExpect(status().isForbidden());
    }
  }

  @Test
  void apiResponsesForbidFramesAndContent() throws Exception {
    mvc.perform(get(TOPICS))
        .andExpect(header().string("Content-Security-Policy", SecurityConfig.API_POLICY))
        .andExpect(header().string("X-Frame-Options", "DENY"))
        .andExpect(header().string("X-Content-Type-Options", "nosniff"))
        .andExpect(header().string("Cache-Control", startsWith("no-cache")));
    // The mail preview keeps its own policy and may be shown in a frame of the UI
    mvc.perform(get("/api/v1/runs/" + Long.MAX_VALUE + "/mail-preview"))
        .andExpect(header().doesNotExist("Content-Security-Policy"))
        .andExpect(header().string("X-Frame-Options", "SAMEORIGIN"));
  }
}
