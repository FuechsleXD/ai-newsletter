package de.fuechsle.ainewsletter;

import static org.assertj.core.api.Assertions.assertThat;

import de.fuechsle.ainewsletter.config.NewsDigestProperties;
import de.fuechsle.ainewsletter.support.PostgresTestSupport;
import de.fuechsle.ainewsletter.web.dev.DevRunController;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AiNewsDigestApplicationTest extends PostgresTestSupport {

  private final int port;
  private final int managementPort;
  private final NewsDigestProperties properties;
  private final ApplicationContext context;

  @Autowired
  AiNewsDigestApplicationTest(
      @Value("${local.server.port}") int port,
      @Value("${local.management.port}") int managementPort,
      NewsDigestProperties properties,
      ApplicationContext context) {
    this.port = port;
    this.managementPort = managementPort;
    this.properties = properties;
    this.context = context;
  }

  @Test
  void contextStartsAndBindsDefaults() {
    assertThat(properties.ai().maxItemsPerModel()).isEqualTo(10);
  }

  @Test
  void healthReportsUpOnTheInternalManagementPortOnly() throws Exception {
    HttpResponse<String> management = get(managementPort, "/actuator/health");
    HttpResponse<String> app = get(port, "/actuator/health");

    assertThat(managementPort).isNotEqualTo(port);
    assertThat(management.statusCode()).isEqualTo(200);
    assertThat(management.body()).contains("\"status\":\"UP\"");
    // Not on the port that Caddy publishes; without a token every path there is 401
    assertThat(app.statusCode()).isEqualTo(401);
  }

  @Test
  void otherActuatorEndpointsAreNotExposed() throws Exception {
    assertThat(get(managementPort, "/actuator/env").statusCode()).isIn(401, 403, 404);
    assertThat(get(managementPort, "/actuator/metrics").statusCode()).isIn(401, 403, 404);
  }

  @Test
  void devEndpointsDoNotExistWithoutProfileDev() throws Exception {
    assertThat(context.getBeanNamesForType(DevRunController.class)).isEmpty();
    try (HttpClient client = HttpClient.newHttpClient()) {
      HttpResponse<String> response =
          client.send(
              HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/dev/topics/1/runs"))
                  .POST(HttpRequest.BodyPublishers.noBody())
                  .build(),
              HttpResponse.BodyHandlers.ofString());

      assertThat(response.statusCode()).isEqualTo(401);
    }
  }

  private static HttpResponse<String> get(int port, String path) throws Exception {
    try (HttpClient client = HttpClient.newHttpClient()) {
      return client.send(
          HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build(),
          HttpResponse.BodyHandlers.ofString());
    }
  }
}
