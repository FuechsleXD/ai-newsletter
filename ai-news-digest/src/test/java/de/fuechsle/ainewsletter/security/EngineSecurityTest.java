package de.fuechsle.ainewsletter.security;

import static org.assertj.core.api.Assertions.assertThat;

import de.fuechsle.ainewsletter.support.PostgresTestSupport;
import de.fuechsle.ainewsletter.support.TestTokens;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * Engine REST API and engine UI over a real server (roadmap 25, ADR-010): the REST API runs in its
 * own Jersey servlet, which MockMvc does not reach.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestTokens.Decoder.class)
class EngineSecurityTest extends PostgresTestSupport {

  private final int port;

  @Autowired
  EngineSecurityTest(@Value("${local.server.port}") int port) {
    this.port = port;
  }

  @Test
  void engineRestNeedsTheTokenOfAnAdmin() throws Exception {
    String count = "/engine-rest/process-definition/count";
    assertThat(get(count, null).statusCode()).isEqualTo(401);
    assertThat(get(count, TestTokens.foreignSignature()).statusCode()).isEqualTo(401);
    assertThat(get(count, TestTokens.viewer()).statusCode()).isEqualTo(403);
    assertThat(get(count, TestTokens.admin()).statusCode()).isEqualTo(200);
    // Only the list of engine names is open (the web client asks for it without a user)
    HttpResponse<String> engines = get("/engine-rest/engine", null);
    assertThat(engines.statusCode()).isEqualTo(200);
    assertThat(engines.body()).isEqualTo("[{\"name\":\"default\"}]");
  }

  @Test
  void adminSeesTheEngineDataDespiteAuthorizationChecks() throws Exception {
    // The process of the app is deployed on start; the group ADMIN has all permissions
    // (EngineAdminAuthorizations), so the checks of the engine do not hide it
    HttpResponse<String> response =
        get("/engine-rest/process-definition/key/digestRun", TestTokens.admin());

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body()).contains("\"key\":\"digestRun\"");
  }

  @Test
  void engineUiIsTheWebClientAndTheClassicWebappsStayClosed() throws Exception {
    HttpResponse<String> client = get("/bpm/", null);
    assertThat(client.statusCode()).isEqualTo(200);
    assertThat(client.headers().firstValue("Content-Type"))
        .hasValueSatisfying(type -> assertThat(type).startsWith("text/html"));
    assertThat(client.headers().firstValue("X-Frame-Options")).contains("DENY");

    for (String legacy : new String[] {"/bpm/app/cockpit/", "/bpm/api/admin/auth/user/default"}) {
      assertThat(get(legacy, TestTokens.admin()).statusCode()).as(legacy).isIn(401, 403);
    }
  }

  @Test
  void apiAllowsNoCrossOriginCalls() throws Exception {
    // The web client registers CORS for all paths; the security chain of the API answers the
    // preflight before that, without allowing the foreign origin
    try (HttpClient http = HttpClient.newHttpClient()) {
      HttpResponse<String> preflight =
          http.send(
              HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/topics"))
                  .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
                  .header("Origin", "https://evil.example.test")
                  .header("Access-Control-Request-Method", "GET")
                  .header("Access-Control-Request-Headers", "authorization")
                  .build(),
              HttpResponse.BodyHandlers.ofString());
      assertThat(preflight.headers().firstValue("Access-Control-Allow-Origin")).isEmpty();
    }
  }

  private HttpResponse<String> get(String path, String token) throws Exception {
    try (HttpClient http = HttpClient.newHttpClient()) {
      HttpRequest.Builder request =
          HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET();
      if (token != null) {
        request.header("Authorization", "Bearer " + token);
      }
      return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
  }
}
