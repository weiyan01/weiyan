package com.agentstudy.microsegmentation.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.server.ResponseStatusException;

/** 使用内存数据库验证策略的保存、校验、排序、更新与删除。 */
@DataJpaTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:microsegmentation-policy-test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class MicrosegmentationPolicyServiceTests {

    @Autowired
    private MicrosegmentationPolicyRepository policyRepository;

    private MicrosegmentationPolicyService policyService;

    @BeforeEach
    void setUp() {
        policyService = new MicrosegmentationPolicyService(policyRepository);
    }

    @Test
    void createsPolicyAndNormalizesServiceNameAndEndpoints() {
        MicrosegmentationPolicyResponse created = policyService.create(request(
                " lms-to-jwgl-https ", PolicyType.WHITELIST,
                PolicyEndpointType.IP, " 10.20.10.11 ",
                PolicyEndpointType.IP, "10.20.11.11",
                null, "https",
                LocalTime.of(8, 0), LocalTime.of(18, 0),
                100, 3600, null, "在线教学平台访问教务系统 HTTPS"));

        assertThat(created.id()).isNotNull();
        assertThat(created.name()).isEqualTo("lms-to-jwgl-https");
        assertThat(created.sourceValue()).isEqualTo("10.20.10.11");
        assertThat(created.service()).isEqualTo("HTTPS");
        assertThat(created.port()).isNull();
        assertThat(created.enabled()).isTrue();
        assertThat(created.activeFrom()).isEqualTo(LocalTime.of(8, 0));
        assertThat(created.frequencyLimit()).isEqualTo(100);
        assertThat(created.createdAt()).isNotNull();
        assertThat(policyRepository.findById(created.id())).isPresent();
    }

    @Test
    void listsBlacklistPoliciesBeforeWhitelistPolicies() {
        policyService.create(request("z-backup-ssh", PolicyType.WHITELIST,
                PolicyEndpointType.IP, "10.20.12.11", PolicyEndpointType.IP, "10.20.10.11",
                22, null, null, null, null, null, null, null));
        policyService.create(request("a-deny-rdp", PolicyType.BLACKLIST,
                PolicyEndpointType.GROUP, "终端办公区", PolicyEndpointType.GROUP, "在线教学平台",
                null, "rdp", null, null, null, null, null, null));
        policyService.create(request("a-allow-https", PolicyType.WHITELIST,
                PolicyEndpointType.IP, "10.20.10.11", PolicyEndpointType.IP, "10.20.11.11",
                null, "https", null, null, null, null, null, null));

        List<MicrosegmentationPolicyResponse> policies = policyService.findAll();

        assertThat(policies).extracting(MicrosegmentationPolicyResponse::name)
                .containsExactly("a-deny-rdp", "a-allow-https", "z-backup-ssh");
        assertThat(policies.getFirst().type()).isEqualTo(PolicyType.BLACKLIST);
    }

    @Test
    void rejectsPortAndServiceThatAreBothPresentOrBothMissing() {
        assertStatus(() -> policyService.create(request("both-rule", PolicyType.WHITELIST,
                PolicyEndpointType.IP, "10.20.10.11", PolicyEndpointType.IP, "10.20.11.11",
                443, "https", null, null, null, null, null, null)),
                HttpStatus.BAD_REQUEST);
        assertStatus(() -> policyService.create(request("empty-rule", PolicyType.WHITELIST,
                PolicyEndpointType.IP, "10.20.10.11", PolicyEndpointType.IP, "10.20.11.11",
                null, null, null, null, null, null, null, null)),
                HttpStatus.BAD_REQUEST);
    }

    @Test
    void rejectsUnknownServiceName() {
        assertStatus(() -> policyService.create(request("unknown-service", PolicyType.WHITELIST,
                PolicyEndpointType.IP, "10.20.10.11", PolicyEndpointType.IP, "10.20.11.11",
                null, "my-custom-daemon", null, null, null, null, null, null)),
                HttpStatus.BAD_REQUEST);
    }

    @Test
    void rejectsIpEndpointThatIsNotAnIpLiteral() {
        assertStatus(() -> policyService.create(request("bad-ip", PolicyType.WHITELIST,
                PolicyEndpointType.IP, "lms-web01", PolicyEndpointType.IP, "10.20.11.11",
                null, "https", null, null, null, null, null, null)),
                HttpStatus.BAD_REQUEST);
    }

    @Test
    void rejectsIncompleteTimeWindowAndFrequency() {
        assertStatus(() -> policyService.create(request("half-window", PolicyType.WHITELIST,
                PolicyEndpointType.IP, "10.20.10.11", PolicyEndpointType.IP, "10.20.11.11",
                null, "https", LocalTime.of(8, 0), null, null, null, null, null)),
                HttpStatus.BAD_REQUEST);
        assertStatus(() -> policyService.create(request("same-window", PolicyType.WHITELIST,
                PolicyEndpointType.IP, "10.20.10.11", PolicyEndpointType.IP, "10.20.11.11",
                null, "https", LocalTime.of(8, 0), LocalTime.of(8, 0), null, null, null, null)),
                HttpStatus.BAD_REQUEST);
        assertStatus(() -> policyService.create(request("half-frequency", PolicyType.WHITELIST,
                PolicyEndpointType.IP, "10.20.10.11", PolicyEndpointType.IP, "10.20.11.11",
                null, "https", null, null, 10, null, null, null)),
                HttpStatus.BAD_REQUEST);
    }

    @Test
    void rejectsDuplicatePolicyNameOnCreateAndUpdate() {
        MicrosegmentationPolicyResponse first = policyService.create(request("duplicate-name", PolicyType.WHITELIST,
                PolicyEndpointType.IP, "10.20.10.11", PolicyEndpointType.IP, "10.20.11.11",
                null, "https", null, null, null, null, null, null));
        MicrosegmentationPolicyResponse second = policyService.create(request("another-name", PolicyType.WHITELIST,
                PolicyEndpointType.IP, "10.20.10.11", PolicyEndpointType.IP, "10.20.11.11",
                443, null, null, null, null, null, null, null));

        assertStatus(() -> policyService.create(request("duplicate-name", PolicyType.BLACKLIST,
                PolicyEndpointType.IP, "10.20.12.11", PolicyEndpointType.IP, "10.20.11.11",
                null, "ssh", null, null, null, null, null, null)),
                HttpStatus.CONFLICT);
        assertStatus(() -> policyService.update(second.id(), request("duplicate-name", PolicyType.WHITELIST,
                PolicyEndpointType.IP, "10.20.10.11", PolicyEndpointType.IP, "10.20.11.11",
                443, null, null, null, null, null, null, null)),
                HttpStatus.CONFLICT);
        assertThat(policyService.findById(first.id()).name()).isEqualTo("duplicate-name");
    }

    @Test
    void updatesExistingPolicyAndKeepsItsIdentity() {
        MicrosegmentationPolicyResponse created = policyService.create(request("allow-mysql", PolicyType.WHITELIST,
                PolicyEndpointType.IP, "10.20.10.11", PolicyEndpointType.IP, "10.20.11.11",
                null, "mysql", null, null, null, null, null, null));

        MicrosegmentationPolicyResponse updated = policyService.update(created.id(), request(
                "deny-mysql-after-hours", PolicyType.BLACKLIST,
                PolicyEndpointType.GROUP, "在线教学平台",
                PolicyEndpointType.GROUP, "教务管理系统",
                3306, null, LocalTime.of(22, 0), LocalTime.of(6, 0),
                5, 60, Boolean.FALSE, "夜间禁止批量查询"));

        assertThat(updated.id()).isEqualTo(created.id());
        assertThat(updated.name()).isEqualTo("deny-mysql-after-hours");
        assertThat(updated.type()).isEqualTo(PolicyType.BLACKLIST);
        assertThat(updated.sourceType()).isEqualTo(PolicyEndpointType.GROUP);
        assertThat(updated.sourceValue()).isEqualTo("在线教学平台");
        assertThat(updated.service()).isNull();
        assertThat(updated.port()).isEqualTo(3306);
        assertThat(updated.activeFrom()).isEqualTo(LocalTime.of(22, 0));
        assertThat(updated.activeTo()).isEqualTo(LocalTime.of(6, 0));
        assertThat(updated.frequencyLimit()).isEqualTo(5);
        assertThat(updated.frequencyWindowSeconds()).isEqualTo(60);
        assertThat(updated.enabled()).isFalse();
        assertThat(updated.createdAt()).isEqualTo(created.createdAt());
        assertThat(updated.updatedAt()).isNotNull();
    }

    /** 验证启用/停用只切换标记，策略其余字段保持不变。 */
    @Test
    void togglesPolicyEnabledStateWithoutChangingTheRule() {
        MicrosegmentationPolicyResponse created = policyService.create(request("toggle-https", PolicyType.BLACKLIST,
                PolicyEndpointType.IP, "10.20.10.11", PolicyEndpointType.IP, "10.20.11.11",
                null, "https", null, null, null, null, null, null));

        MicrosegmentationPolicyResponse disabled = policyService.setEnabled(created.id(), false);
        assertThat(disabled.enabled()).isFalse();
        assertThat(disabled.name()).isEqualTo(created.name());
        assertThat(disabled.service()).isEqualTo("HTTPS");
        assertThat(policyRepository.findById(created.id()).orElseThrow().isEnabled()).isFalse();

        MicrosegmentationPolicyResponse enabled = policyService.setEnabled(created.id(), true);
        assertThat(enabled.enabled()).isTrue();
        assertStatus(() -> policyService.setEnabled(UUID.randomUUID(), true), HttpStatus.NOT_FOUND);
    }

    @Test
    void deletesPolicyAndReportsMissingIds() {
        MicrosegmentationPolicyResponse created = policyService.create(request("temporary-rule", PolicyType.WHITELIST,
                PolicyEndpointType.IP, "10.20.10.11", PolicyEndpointType.IP, "10.20.11.11",
                443, null, null, null, null, null, null, null));

        policyService.delete(created.id());

        assertThat(policyRepository.findById(created.id())).isEmpty();
        assertStatus(() -> policyService.findById(created.id()), HttpStatus.NOT_FOUND);
        assertStatus(() -> policyService.delete(created.id()), HttpStatus.NOT_FOUND);
        assertStatus(() -> policyService.findById(UUID.randomUUID()), HttpStatus.NOT_FOUND);
    }

    private static MicrosegmentationPolicyRequest request(
            String name,
            PolicyType type,
            PolicyEndpointType sourceType,
            String sourceValue,
            PolicyEndpointType destinationType,
            String destinationValue,
            Integer port,
            String service,
            LocalTime activeFrom,
            LocalTime activeTo,
            Integer frequencyLimit,
            Integer frequencyWindowSeconds,
            Boolean enabled,
            String description) {
        return new MicrosegmentationPolicyRequest(name, type, sourceType, sourceValue,
                destinationType, destinationValue, port, service, activeFrom, activeTo,
                frequencyLimit, frequencyWindowSeconds, enabled, description);
    }

    private static void assertStatus(org.assertj.core.api.ThrowableAssert.ThrowingCallable callable,
            HttpStatus expected) {
        assertThatThrownBy(callable)
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        exception -> assertThat(exception.getStatusCode()).isEqualTo(expected));
    }
}