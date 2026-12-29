package com.agentstudy.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

/** 验证网关前缀剥离、API 路由范围和本地存活探针。 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayApplicationTests {

    private static HttpServer upstream;

    @LocalServerPort
    private int port;

    @DynamicPropertySource
    static void upstreamProperties(DynamicPropertyRegistry registry) throws IOException {
        // 使用随机端口的临时上游，确保路由测试不依赖真实业务服务。
        upstream = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        upstream.createContext("/", exchange -> {
            String requestBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] body = (exchange.getRequestURI().toString() + requestBody).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/plain");
            exchange.sendResponseHeaders(exchange.getRequestMethod().equals("POST") ? 201 : 200, body.length);
            try (var output = exchange.getResponseBody()) {
                output.write(body);
            } finally {
                exchange.close();
            }
        });
        upstream.start();
        registry.add("SERVICE_URI", () -> "http://127.0.0.1:" + upstream.getAddress().getPort());
        registry.add("COMPLIANCE_SERVICE_URI", () -> "http://127.0.0.1:" + upstream.getAddress().getPort());
        registry.add("HOST_DEFENSE_SERVICE_URI", () -> "http://127.0.0.1:" + upstream.getAddress().getPort());
        registry.add("MICROSEGMENTATION_SERVICE_URI", () -> "http://127.0.0.1:" + upstream.getAddress().getPort());
    }

    @AfterAll
    static void stopUpstream() {
        if (upstream != null) {
            upstream.stop(0);
        }
    }

    /** 确认 API 前缀被移除且查询字符串原样传给上游。 */
    @Test
    void routesApiRequestsAndStripsPrefix() {
        client().get().uri("/api/example?limit=2")
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class).isEqualTo("/example?limit=2");
    }

    @ParameterizedTest
    @CsvSource({
            "/api/compliance/hosts, /compliance/hosts",
            "/api/compliance/hosts?item=WEAK_PASSWORD, /compliance/hosts?item=WEAK_PASSWORD",
            "/api/host-defense/hosts, /host-defense/hosts",
            "/api/host-defense/hosts?item=DDOS, /host-defense/hosts?item=DDOS",
            "/api/microsegmentation/flows, /microsegmentation/flows"
    })
    void routesHostFindingQueries(String path, String destination) {
        client().get().uri(path).exchange().expectStatus().isOk()
                .expectBody(String.class).isEqualTo(destination);
    }

    /** 确认非 API 请求不会落入业务路由。 */
    @Test
    void doesNotRoutePathsOutsideApi() {
        client().get().uri("/example")
                .exchange()
                .expectStatus().isNotFound();
    }

    /** 网关进程存活时，本地 liveness 探针应返回 UP。 */
    @Test
    void exposesLocalLivenessProbe() {
        client().get().uri("/actuator/health/liveness")
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.status").isEqualTo("UP");
    }

    /** 验证统一入口按分类改写路径，并原样转发告警请求体。 */
    @ParameterizedTest
    @CsvSource({
            "compliance, /intrusion-alerts",
            "host-defense, /vulnerability-alerts",
            "microsegmentation, /microsegmentation-alerts"
    })
    void routesIngestRequests(String category, String destination) {
        client().post().uri("/api/ingest/" + category)
                .header("Content-Type", "application/json")
                .bodyValue("{\"title\":\"test\"}")
                .exchange().expectStatus().isCreated()
                .expectBody(String.class).isEqualTo(destination + "{\"title\":\"test\"}");
    }

    /** 未知分类和错误方法不能落入通用业务路由。 */
    @Test
    void rejectsInvalidIngestRequests() {
        client().post().uri("/api/ingest/unknown").exchange().expectStatus().isBadRequest();
        client().get().uri("/api/ingest/compliance").exchange().expectStatus().isBadRequest();
        client().post().uri("/api/ingest/compliance/observations/key")
                .exchange().expectStatus().isBadRequest();
    }

    @Test
    void routesComplianceObservationsWithoutChangingKeyOrBody() {
        client().put().uri("/api/ingest/compliance/observations/57cba68c-61fb-4e77-a154-13d3587fb31f")
                .header("Content-Type", "application/json").bodyValue("{\"status\":\"RESOLVED\"}")
                .exchange().expectStatus().isOk().expectBody(String.class)
                .isEqualTo("/intrusion-alerts/observations/57cba68c-61fb-4e77-a154-13d3587fb31f"
                        + "{\"status\":\"RESOLVED\"}");
    }

    /** 通过真实网关和临时上游运行模拟器，验证三类告警及成功统计。 */
    @Test
    void simulatorSendsAllCategories() throws Exception {
        Path script = Path.of("..", "scripts", "simulate-alerts.sh").toAbsolutePath();
        Process process = new ProcessBuilder("bash", script.toString(),
                "--base-url", "http://localhost:" + port,
                "--count", "3", "--interval", "0", "--duration", "30")
                .redirectErrorStream(true).start();
        if (!process.waitFor(40, java.util.concurrent.TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new AssertionError("Simulator did not finish within 40 seconds");
        }
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(process.exitValue()).as(output).isZero();
        assertThat(output)
                .contains("sent=3 success=3 failed=0")
                .contains("\"testData\":true", "\"testBatchId\":")
                .contains("/intrusion-alerts", "/vulnerability-alerts", "/microsegmentation-alerts");
    }

    /** HTTP 错误必须计入失败统计并返回非零退出码，不做重试。 */
    @Test
    void simulatorReportsHttpFailures() throws Exception {
        Process process = new ProcessBuilder("bash",
                Path.of("..", "scripts", "simulate-alerts.sh").toAbsolutePath().toString(),
                "--base-url", "http://localhost:" + port + "/invalid",
                "--count", "1", "--interval", "0", "--duration", "30")
                .redirectErrorStream(true).start();
        if (!process.waitFor(40, java.util.concurrent.TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new AssertionError("Simulator did not finish within 40 seconds");
        }
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(process.exitValue()).as(output).isEqualTo(1);
        assertThat(output).contains("HTTP 404", "sent=1 success=0 failed=1");
    }

    private WebTestClient client() {
        return WebTestClient.bindToServer()
                .baseUrl("http://localhost:" + port)
                .responseTimeout(Duration.ofSeconds(10))
                .build();
    }
}
