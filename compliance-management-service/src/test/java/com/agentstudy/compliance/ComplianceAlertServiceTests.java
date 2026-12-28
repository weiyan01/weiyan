package com.agentstudy.compliance;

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

/** 使用 mock 存储验证合规告警映射到共享 ES 索引的内容。 */
@ExtendWith(MockitoExtension.class)
class ComplianceAlertServiceTests {

    @Mock
    private ElasticsearchDocumentStore documentStore;

    /** 验证类别、类型、级别、检测时间和自定义详情均被写入。 */
    @Test
    @SuppressWarnings("unchecked")
    void writesComplianceAlertToConfiguredIndex() throws Exception {
        ComplianceAlertService service = new ComplianceAlertService(documentStore, "alerts-test");
        Instant detectedAt = Instant.parse("2026-12-23T12:00:00Z");

        ComplianceAlertResponse response = service.create(new ComplianceAlertRequest(
                ComplianceAlertType.BRUTE_FORCE, ComplianceAlertSeverity.HIGH, "SSH brute force", null,
                "worker-01", "198.51.100.8", "192.0.2.10", detectedAt, Map.of("attempts", 20)));

        ArgumentCaptor<Map<String, Object>> document = ArgumentCaptor.forClass(Map.class);
        verify(documentStore).index(eq("alerts-test"), eq(response.id()), document.capture());
        assertThat(response.index()).isEqualTo("alerts-test");
        assertThat(document.getValue())
                .containsEntry("category", "INTRUSION")
                .containsEntry("type", "BRUTE_FORCE")
                .containsEntry("severity", "HIGH")
                .containsEntry("status", "OPEN")
                .containsEntry("detectedAt", "2026-12-23T12:00:00Z")
                .containsEntry("details", Map.of("attempts", 20));
    }
}
