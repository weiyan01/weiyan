package com.agentstudy.compliance.finding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.agentstudy.compliance.ComplianceAlertSeverity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** 验证六类记录的持久化、主机统计、筛选及只读查询接口。 */
@DataJpaTest
@Import(ComplianceQueryService.class)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:compliance-test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class HostFindingRepositoryTests {

    private static final String HOST_IP = "192.0.2.10";

    private static final String OTHER_HOST_IP = "192.0.2.11";

    @Autowired
    private ComplianceBaselineRepository complianceBaselineRepository;

    @Autowired
    private VulnerabilityRepository vulnerabilityRepository;

    @Autowired
    private MalwareRepository malwareRepository;

    @Autowired
    private WeakPasswordRepository weakPasswordRepository;

    @Autowired
    private HighRiskPortRepository highRiskPortRepository;

    @Autowired
    private FileIntegrityRecordRepository fileIntegrityRecordRepository;

    @Autowired
    private ComplianceQueryService queryService;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void aggregatesOpenFindingsByHostAndKeepsGlobalTotalsWhenSelectingAnItem() {
        createAssets();
        Instant detectedAt = Instant.parse("2026-12-27T08:00:00Z");
        vulnerabilityRepository.saveAndFlush(new Vulnerability(
                HOST_IP, ComplianceAlertSeverity.HIGH, detectedAt, null, "主机漏洞", null, null, null));
        weakPasswordRepository.saveAndFlush(new WeakPassword(
                HOST_IP, ComplianceAlertSeverity.HIGH, detectedAt, "SSH", 22, "test-account", null));
        highRiskPortRepository.saveAndFlush(new HighRiskPort(
                HOST_IP, ComplianceAlertSeverity.MEDIUM, detectedAt, 6379, "TCP", "redis", null));
        malwareRepository.saveAndFlush(new Malware(
                HOST_IP, ComplianceAlertSeverity.HIGH, detectedAt, "测试恶意代码", "TEST", null, null, null));
        fileIntegrityRecordRepository.saveAndFlush(new FileIntegrityRecord(
                HOST_IP, ComplianceAlertSeverity.HIGH, detectedAt, "/etc/passwd", "MODIFIED", null, null, null));
        complianceBaselineRepository.saveAndFlush(new ComplianceBaseline(
                HOST_IP, ComplianceAlertSeverity.MEDIUM, detectedAt, "主机基线", "SSH 配置", "no", "yes", null));
        vulnerabilityRepository.saveAndFlush(new Vulnerability(
                HOST_IP, ComplianceAlertSeverity.HIGH, null, null, "第二条漏洞", null, null, null));
        vulnerabilityRepository.saveAndFlush(new Vulnerability(
                "192.0.2.99", ComplianceAlertSeverity.LOW, null, null, "未登记主机漏洞", null, null, null));
        WeakPassword resolved = weakPasswordRepository.saveAndFlush(new WeakPassword(
                HOST_IP, ComplianceAlertSeverity.LOW, null, "SSH", 22, "resolved", null));
        WeakPassword ignored = weakPasswordRepository.saveAndFlush(new WeakPassword(
                OTHER_HOST_IP, ComplianceAlertSeverity.LOW, null, "SSH", 22, "ignored", null));
        jdbc.update("UPDATE weak_passwords SET status = 'RESOLVED' WHERE id = ?", resolved.getId());
        jdbc.update("UPDATE weak_passwords SET status = 'IGNORED' WHERE id = ?", ignored.getId());

        ComplianceOverview overview = queryService.overview(null);
        assertThat(overview.items()).hasSize(6);
        assertThat(overview.items()).extracting(ComplianceOverview.ItemTotal::total)
                .containsExactly(3L, 1L, 1L, 1L, 1L, 1L);
        assertThat(overview.hosts()).hasSize(3);
        assertThat(overview.hosts()).filteredOn(host -> host.hostIp().equals(HOST_IP))
                .singleElement().satisfies(host -> {
                    assertThat(host.findingCount()).isEqualTo(7);
                    assertThat(host.hostGroup()).isEqualTo("教学");
                    assertThat(host.tags()).containsExactly("数据库", "课程资源");
                });
        assertThat(overview.hosts()).filteredOn(host -> host.hostIp().equals(OTHER_HOST_IP))
                .singleElement().satisfies(host -> {
                    assertThat(host.findingCount()).isZero();
                    assertThat(host.hostGroup()).isNull();
                    assertThat(host.tags()).isEmpty();
                });
        assertThat(overview.hosts()).filteredOn(host -> host.hostIp().equals("192.0.2.99"))
                .singleElement().satisfies(host -> {
                    assertThat(host.hostId()).isNull();
                    assertThat(host.findingCount()).isEqualTo(1);
                });

        ComplianceOverview selected = queryService.overview(ComplianceItem.WEAK_PASSWORD);
        assertThat(selected.items()).isEqualTo(overview.items());
        assertThat(selected.selectedItem()).isEqualTo(ComplianceItem.WEAK_PASSWORD);
        assertThat(selected.hosts()).singleElement().satisfies(host -> {
            assertThat(host.hostIp()).isEqualTo(HOST_IP);
            assertThat(host.findingCount()).isEqualTo(1);
        });
    }

    @Test
    void returnsZeroCountsAndRejectsUnknownComplianceItems() throws Exception {
        createAssets();
        ComplianceOverview overview = queryService.overview(null);
        assertThat(overview.items()).allSatisfy(item -> assertThat(item.total()).isZero());
        assertThat(overview.hosts()).hasSize(2)
                .allSatisfy(host -> assertThat(host.findingCount()).isZero());
        for (ComplianceItem item : ComplianceItem.values()) {
            assertThat(queryService.overview(item).hosts()).isEmpty();
        }
        var mvc = MockMvcBuilders.standaloneSetup(new ComplianceQueryController(queryService)).build();
        mvc.perform(get("/compliance/hosts").param("item", "WEAK_PASSWORD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.selectedItem").value("WEAK_PASSWORD"))
                .andExpect(jsonPath("$.hosts").isEmpty())
                .andExpect(jsonPath("$.items.length()").value(6));
        mvc.perform(get("/compliance/hosts").param("item", "unknown"))
                .andExpect(status().isBadRequest());
    }

    private void createAssets() {
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS hosts (
                    id UUID PRIMARY KEY, hostname VARCHAR(255), ip_address VARCHAR(45),
                    host_group VARCHAR(100), tags VARCHAR(2000))
                """);
        jdbc.update("INSERT INTO hosts VALUES (?, ?, ?, ?, ?)",
                UUID.randomUUID(), "teaching-db", HOST_IP, "教学", "数据库;课程资源");
        jdbc.update("INSERT INTO hosts VALUES (?, ?, ?, ?, ?)",
                UUID.randomUUID(), "library-web", OTHER_HOST_IP, null, null);
    }

    /** 确认六类不合规记录都能按主机 IP 写入并读取，且时间戳与默认状态正确。 */
    @Test
    void storesEveryFindingTypeForHostIp() {
        Instant detectedAt = Instant.parse("2026-12-27T08:00:00Z");

        ComplianceBaseline baseline = complianceBaselineRepository.saveAndFlush(new ComplianceBaseline(
                HOST_IP, ComplianceAlertSeverity.MEDIUM, detectedAt,
                "Linux 安全基线", "SSH 禁止 root 登录", "PermitRootLogin no", "PermitRootLogin yes", null));
        Vulnerability vulnerability = vulnerabilityRepository.saveAndFlush(new Vulnerability(
                HOST_IP, ComplianceAlertSeverity.CRITICAL, detectedAt,
                "CVE-2024-6387", "OpenSSH 远程代码执行", new BigDecimal("8.1"), "openssh 9.2", null));
        Malware malware = malwareRepository.saveAndFlush(new Malware(
                HOST_IP, ComplianceAlertSeverity.HIGH, detectedAt,
                "Mirai", "BOTNET", "/tmp/.x", "d41d8cd98f00b204e9800998ecf8427e", null));
        WeakPassword weakPassword = weakPasswordRepository.saveAndFlush(new WeakPassword(
                HOST_IP, ComplianceAlertSeverity.HIGH, detectedAt,
                "SSH", 22, "root", "账号使用字典口令"));
        HighRiskPort highRiskPort = highRiskPortRepository.saveAndFlush(new HighRiskPort(
                HOST_IP, ComplianceAlertSeverity.MEDIUM, detectedAt,
                6379, "TCP", "redis", "未授权访问风险"));
        FileIntegrityRecord integrity = fileIntegrityRecordRepository.saveAndFlush(new FileIntegrityRecord(
                HOST_IP, ComplianceAlertSeverity.HIGH, detectedAt,
                "/etc/passwd", "MODIFIED", "expected-hash", "actual-hash", null));

        assertThat(complianceBaselineRepository.findByHostIp(HOST_IP))
                .singleElement()
                .satisfies(record -> {
                    assertThat(record.getId()).isEqualTo(baseline.getId());
                    assertThat(record.getBaselineName()).isEqualTo("Linux 安全基线");
                    assertThat(record.getStatus()).isEqualTo(FindingStatus.OPEN);
                    assertThat(record.getDetectedAt()).isEqualTo(detectedAt);
                    assertThat(record.getCreatedAt()).isNotNull();
                    assertThat(record.getUpdatedAt()).isNotNull();
                });
        assertThat(vulnerabilityRepository.findByHostIp(HOST_IP))
                .singleElement()
                .satisfies(record -> {
                    assertThat(record.getId()).isEqualTo(vulnerability.getId());
                    assertThat(record.getCvssScore()).isEqualByComparingTo("8.1");
                });
        assertThat(malwareRepository.findByHostIp(HOST_IP))
                .singleElement()
                .extracting(Malware::getId)
                .isEqualTo(malware.getId());
        assertThat(weakPasswordRepository.findByHostIp(HOST_IP))
                .singleElement()
                .extracting(WeakPassword::getAccountName)
                .isEqualTo("root");
        assertThat(highRiskPortRepository.findByHostIp(HOST_IP))
                .singleElement()
                .extracting(HighRiskPort::getPort)
                .isEqualTo(6379);
        assertThat(fileIntegrityRecordRepository.findByHostIp(HOST_IP))
                .singleElement()
                .satisfies(record -> {
                    assertThat(record.getId()).isEqualTo(integrity.getId());
                    assertThat(record.getChangeType()).isEqualTo("MODIFIED");
                });
    }

    /** 确认查询只返回目标主机 IP 的记录，不会混入其他主机的数据。 */
    @Test
    void filtersFindingsByHostIp() {
        vulnerabilityRepository.saveAndFlush(new Vulnerability(
                OTHER_HOST_IP, ComplianceAlertSeverity.LOW, null,
                "CVE-2023-0001", "示例漏洞", null, null, null));

        assertThat(vulnerabilityRepository.findByHostIp(HOST_IP)).isEmpty();
        assertThat(vulnerabilityRepository.findByHostIp(OTHER_HOST_IP)).hasSize(1);
    }
}