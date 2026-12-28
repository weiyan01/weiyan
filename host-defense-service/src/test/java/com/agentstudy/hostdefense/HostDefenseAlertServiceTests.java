package com.agentstudy.hostdefense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.Map;

import com.agentstudy.common.elasticsearch.ElasticsearchDocumentStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** 使用 mock 存储验证主机防御告警字段映射和目标索引。 */
@ExtendWith(MockitoExtension.class)
class HostDefenseAlertServiceTests {

    @Mock
    private ElasticsearchDocumentStore documentStore;

    /** 验证 CVE、CVSS、组件和修复建议随告警写入。 */
    @Test
    @SuppressWarnings("unchecked")
    void writesHostDefenseAlertToConfiguredIndex() throws Exception {
        HostDefenseAlertService service = new HostDefenseAlertService(documentStore, "alerts-test");
        Instant discoveredAt = Instant.parse("2026-12-24T01:00:00Z");

        HostDefenseAlertResponse response = service.create(new HostDefenseAlertRequest(
                HostDefenseAlertType.SOFTWARE, HostDefenseAlertSeverity.CRITICAL, "OpenSSH RCE", null,
                "CVE-2024-6387", 8.1, "worker-01", "openssh 9.2", "upgrade to 9.8", discoveredAt, null));

        ArgumentCaptor<Map<String, Object>> document = ArgumentCaptor.forClass(Map.class);
        verify(documentStore).index(eq("alerts-test"), eq(response.id()), document.capture());
        assertThat(response.index()).isEqualTo("alerts-test");
        assertThat(document.getValue())
                .containsEntry("category", "VULNERABILITY")
                .containsEntry("type", "SOFTWARE")
                .containsEntry("severity", "CRITICAL")
                .containsEntry("cveId", "CVE-2024-6387")
                .containsEntry("cvssScore", 8.1)
                .containsEntry("detectedAt", "2026-12-24T01:00:00Z")
                .containsEntry("details", Map.of());
    }
}
