package com.agentstudy.microsegmentation.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.UUID;

import javax.sql.DataSource;

import com.agentstudy.microsegmentation.MicrosegmentationAlertSeverity;
import com.agentstudy.microsegmentation.MicrosegmentationAlertType;
import com.agentstudy.microsegmentation.flow.MicrosegmentationFlow;
import com.agentstudy.microsegmentation.flow.MicrosegmentationFlowRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 使用内存数据库验证判定逻辑：黑名单优先、默认拒绝、分组端点解析、
 * 生效时间段、访问频次上限，以及请求参数校验。
 * 关闭测试事务以便通过原生 SQL 准备主机清单并提交流量明细。
 */
@DataJpaTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:microsegmentation-policy-evaluation-test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PolicyEvaluationServiceTests {

    private static final String LMS_IP = "10.20.10.11";

    private static final String JWGL_IP = "10.20.11.11";

    private static final String LMS_GROUP = "在线教学平台";

    private static final String JWGL_GROUP = "教务管理系统";

    @Autowired
    private MicrosegmentationPolicyRepository policyRepository;

    @Autowired
    private MicrosegmentationFlowRepository flowRepository;

    @Autowired
    private DataSource dataSource;

    private JdbcTemplate jdbc;

    private PolicyEvaluationService evaluationService;

    @BeforeEach
    void setUp() {
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("CREATE TABLE IF NOT EXISTS hosts ("
                + "id uuid primary key, hostname varchar(255) not null, "
                + "ip_address varchar(45) not null, host_group varchar(100), tags varchar(2000))");
        jdbc.update("DELETE FROM hosts");
        jdbc.update("DELETE FROM microsegmentation_flows");
        policyRepository.deleteAll();
        jdbc.update("INSERT INTO hosts VALUES (?, ?, ?, ?, ?)",
                UUID.randomUUID(), "lms-web01", LMS_IP, LMS_GROUP, "自测;物理机;麒麟V10");
        jdbc.update("INSERT INTO hosts VALUES (?, ?, ?, ?, ?)",
                UUID.randomUUID(), "jwgl-db01", JWGL_IP, JWGL_GROUP, "自测;物理机;达梦");
        evaluationService = new PolicyEvaluationService(
                new PolicyMatcher(policyRepository, flowRepository, jdbc));
    }

    @Test
    void allowsWhenWhitelistMatchesIpEndpointsAndServiceName() {
        savePolicy("allow-lms-to-jwgl", PolicyType.WHITELIST,
                PolicyEndpointType.IP, LMS_IP, PolicyEndpointType.IP, JWGL_IP,
                "https", null, null, null, null, null, true);
        Instant at = atLocalTime(LocalTime.of(10, 0));

        PolicyEvaluationResponse response = evaluationService.evaluate(
                new PolicyEvaluationRequest(LMS_IP, JWGL_IP, null, "https", at));

        assertThat(response.decision()).isEqualTo(PolicyDecision.ALLOW);
        assertThat(response.reason()).isEqualTo(PolicyDecisionReason.WHITELIST_MATCH);
        assertThat(response.effectivePort()).isEqualTo(443);
        assertThat(response.sourceGroup()).isEqualTo(LMS_GROUP);
        assertThat(response.destinationGroup()).isEqualTo(JWGL_GROUP);
        assertThat(response.evaluatedAt()).isEqualTo(at);
        assertThat(response.matchedPolicies()).singleElement()
                .satisfies(matched -> {
                    assertThat(matched.name()).isEqualTo("allow-lms-to-jwgl");
                    assertThat(matched.service()).isEqualTo("HTTPS");
                });
    }

    @Test
    void deniesWhenBlacklistAlsoMatchesTheSameTraffic() {
        savePolicy("allow-lms-to-jwgl", PolicyType.WHITELIST,
                PolicyEndpointType.IP, LMS_IP, PolicyEndpointType.IP, JWGL_IP,
                null, 443, null, null, null, null, true);
        savePolicy("deny-lms-to-jwgl", PolicyType.BLACKLIST,
                PolicyEndpointType.GROUP, LMS_GROUP, PolicyEndpointType.GROUP, JWGL_GROUP,
                "https", null, null, null, null, null, true);
        Instant at = atLocalTime(LocalTime.of(10, 0));

        PolicyEvaluationResponse response = evaluationService.evaluate(
                new PolicyEvaluationRequest(LMS_IP, JWGL_IP, 443, null, at));

        assertThat(response.decision()).isEqualTo(PolicyDecision.DENY);
        assertThat(response.reason()).isEqualTo(PolicyDecisionReason.BLACKLIST_MATCH);
        assertThat(response.matchedPolicies()).hasSize(2)
                .extracting(PolicyEvaluationResponse.MatchedPolicy::type)
                .containsExactly(PolicyType.BLACKLIST, PolicyType.WHITELIST);
    }

    @Test
    void deniesByDefaultWhenNoPolicyMatchesThePort() {
        savePolicy("allow-lms-to-jwgl-https", PolicyType.WHITELIST,
                PolicyEndpointType.IP, LMS_IP, PolicyEndpointType.IP, JWGL_IP,
                "https", null, null, null, null, null, true);
        Instant at = atLocalTime(LocalTime.of(10, 0));

        PolicyEvaluationResponse response = evaluationService.evaluate(
                new PolicyEvaluationRequest(LMS_IP, JWGL_IP, 8443, null, at));

        assertThat(response.decision()).isEqualTo(PolicyDecision.DENY);
        assertThat(response.reason()).isEqualTo(PolicyDecisionReason.NO_MATCH);
        assertThat(response.effectivePort()).isEqualTo(8443);
        assertThat(response.sourceGroup()).isEqualTo(LMS_GROUP);
        assertThat(response.matchedPolicies()).isEmpty();
    }

    @Test
    void resolvesGroupEndpointsFromTheHostInventory() {
        savePolicy("allow-platform-to-jwgl-db", PolicyType.WHITELIST,
                PolicyEndpointType.GROUP, LMS_GROUP, PolicyEndpointType.GROUP, JWGL_GROUP,
                "dm8", null, null, null, null, null, true);
        Instant at = atLocalTime(LocalTime.of(10, 0));

        PolicyEvaluationResponse matched = evaluationService.evaluate(
                new PolicyEvaluationRequest(LMS_IP, JWGL_IP, null, "dm8", at));
        assertThat(matched.decision()).isEqualTo(PolicyDecision.ALLOW);
        assertThat(matched.effectivePort()).isEqualTo(5236);

        PolicyEvaluationResponse unknownSource = evaluationService.evaluate(
                new PolicyEvaluationRequest("10.20.99.1", JWGL_IP, 5236, null, at));
        assertThat(unknownSource.decision()).isEqualTo(PolicyDecision.DENY);
        assertThat(unknownSource.reason()).isEqualTo(PolicyDecisionReason.NO_MATCH);
        assertThat(unknownSource.sourceGroup()).isNull();
        assertThat(unknownSource.destinationGroup()).isEqualTo(JWGL_GROUP);
    }

    @Test
    void limitsWhitelistMatchesToTheConfiguredActiveWindow() {
        savePolicy("allow-office-hours", PolicyType.WHITELIST,
                PolicyEndpointType.IP, LMS_IP, PolicyEndpointType.IP, JWGL_IP,
                null, 443, LocalTime.of(8, 0), LocalTime.of(18, 0), null, null, true);
        savePolicy("allow-night-batch", PolicyType.WHITELIST,
                PolicyEndpointType.IP, LMS_IP, PolicyEndpointType.IP, JWGL_IP,
                null, 8443, LocalTime.of(22, 0), LocalTime.of(6, 0), null, null, true);

        PolicyEvaluationResponse duringWindow = evaluationService.evaluate(
                new PolicyEvaluationRequest(LMS_IP, JWGL_IP, 443, null, atLocalTime(LocalTime.of(10, 0))));
        assertThat(duringWindow.decision()).isEqualTo(PolicyDecision.ALLOW);

        PolicyEvaluationResponse afterWindow = evaluationService.evaluate(
                new PolicyEvaluationRequest(LMS_IP, JWGL_IP, 443, null, atLocalTime(LocalTime.of(20, 0))));
        assertThat(afterWindow.decision()).isEqualTo(PolicyDecision.DENY);
        assertThat(afterWindow.reason()).isEqualTo(PolicyDecisionReason.NO_MATCH);

        PolicyEvaluationResponse acrossMidnight = evaluationService.evaluate(
                new PolicyEvaluationRequest(LMS_IP, JWGL_IP, 8443, null, atLocalTime(LocalTime.of(23, 30))));
        assertThat(acrossMidnight.decision()).isEqualTo(PolicyDecision.ALLOW);
        assertThat(acrossMidnight.reason()).isEqualTo(PolicyDecisionReason.WHITELIST_MATCH);
    }

    @Test
    void deniesWhitelistedAccessOnceTheFrequencyLimitIsReached() {
        savePolicy("allow-https-limited", PolicyType.WHITELIST,
                PolicyEndpointType.IP, LMS_IP, PolicyEndpointType.IP, JWGL_IP,
                "https", null, null, null, 2, 3600, true);
        Instant at = atLocalTime(LocalTime.of(10, 0));
        saveFlow(at.minusSeconds(60), 443);
        saveFlow(at.minusSeconds(120), 443);
        saveFlow(at.minusSeconds(7200), 443);

        PolicyEvaluationResponse exceeded = evaluationService.evaluate(
                new PolicyEvaluationRequest(LMS_IP, JWGL_IP, 443, null, at));
        assertThat(exceeded.decision()).isEqualTo(PolicyDecision.DENY);
        assertThat(exceeded.reason()).isEqualTo(PolicyDecisionReason.FREQUENCY_EXCEEDED);
        assertThat(exceeded.observedAccesses()).isEqualTo(2);
        assertThat(exceeded.matchedPolicies()).hasSize(1);

        policyRepository.deleteAll();
        savePolicy("allow-https-limited", PolicyType.WHITELIST,
                PolicyEndpointType.IP, LMS_IP, PolicyEndpointType.IP, JWGL_IP,
                "https", null, null, null, 3, 3600, true);

        PolicyEvaluationResponse withinLimit = evaluationService.evaluate(
                new PolicyEvaluationRequest(LMS_IP, JWGL_IP, 443, null, at));
        assertThat(withinLimit.decision()).isEqualTo(PolicyDecision.ALLOW);
        assertThat(withinLimit.reason()).isEqualTo(PolicyDecisionReason.WHITELIST_MATCH);
        assertThat(withinLimit.observedAccesses()).isEqualTo(2);
    }

    @Test
    void ignoresDisabledPolicies() {
        savePolicy("disabled-whitelist", PolicyType.WHITELIST,
                PolicyEndpointType.IP, LMS_IP, PolicyEndpointType.IP, JWGL_IP,
                "https", null, null, null, null, null, false);
        Instant at = atLocalTime(LocalTime.of(10, 0));

        PolicyEvaluationResponse response = evaluationService.evaluate(
                new PolicyEvaluationRequest(LMS_IP, JWGL_IP, 443, null, at));

        assertThat(response.decision()).isEqualTo(PolicyDecision.DENY);
        assertThat(response.reason()).isEqualTo(PolicyDecisionReason.NO_MATCH);
        assertThat(response.matchedPolicies()).isEmpty();
    }

    @Test
    void rejectsEvaluationRequestsWithoutAUsableRule() {
        Instant at = atLocalTime(LocalTime.of(10, 0));

        assertBadRequest(new PolicyEvaluationRequest(LMS_IP, JWGL_IP, null, null, at));
        assertBadRequest(new PolicyEvaluationRequest(LMS_IP, JWGL_IP, null, "unknown-service", at));
        assertBadRequest(new PolicyEvaluationRequest(LMS_IP, JWGL_IP, 8443, "https", at));
        assertBadRequest(new PolicyEvaluationRequest("lms-web01", JWGL_IP, 443, null, at));
        assertBadRequest(new PolicyEvaluationRequest(LMS_IP, "not-an-ip", 443, null, at));
    }

    @Test
    void acceptsPortAndServiceWhenTheyReferToTheSamePort() {
        Instant at = atLocalTime(LocalTime.of(10, 0));

        PolicyEvaluationResponse response = evaluationService.evaluate(
                new PolicyEvaluationRequest(LMS_IP, JWGL_IP, 443, "https", at));

        assertThat(response.effectivePort()).isEqualTo(443);
        assertThat(response.decision()).isEqualTo(PolicyDecision.DENY);
        assertThat(response.reason()).isEqualTo(PolicyDecisionReason.NO_MATCH);
    }

    private void saveFlow(Instant detectedAt, int destinationPort) {
        flowRepository.saveAndFlush(new MicrosegmentationFlow(
                LMS_IP, MicrosegmentationAlertSeverity.MEDIUM, detectedAt,
                MicrosegmentationAlertType.OTHER, LMS_IP, JWGL_IP,
                null, destinationPort, "TCP", "OUTBOUND", null, null, null));
    }

    private void savePolicy(
            String name,
            PolicyType type,
            PolicyEndpointType sourceType,
            String sourceValue,
            PolicyEndpointType destinationType,
            String destinationValue,
            String service,
            Integer port,
            LocalTime activeFrom,
            LocalTime activeTo,
            Integer frequencyLimit,
            Integer frequencyWindowSeconds,
            boolean enabled) {
        policyRepository.saveAndFlush(new MicrosegmentationPolicy(
                name, type, sourceType, sourceValue, destinationType, destinationValue,
                service == null ? null : NetworkService.resolve(service).orElseThrow().name(),
                port, activeFrom, activeTo, frequencyLimit, frequencyWindowSeconds,
                enabled, null));
    }

    private static Instant atLocalTime(LocalTime time) {
        return LocalDate.of(2026, 12, 28).atTime(time)
                .atZone(ZoneId.systemDefault()).toInstant();
    }

    private void assertBadRequest(PolicyEvaluationRequest request) {
        assertThatThrownBy(() -> evaluationService.evaluate(request))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    }
}