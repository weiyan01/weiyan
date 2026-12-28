package com.agentstudy.microsegmentation;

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

/** 使用 mock 存储验证微隔离服务只提交告警文档，不执行其他操作。 */
@ExtendWith(MockitoExtension.class)
class MicrosegmentationAlertServiceTests {

    @Mock
    private ElasticsearchDocumentStore documentStore;

    /** 验证网络流量和策略元数据被写入配置索引。 */
    @Test
    @SuppressWarnings("unchecked")
    void writesAlertDataToConfiguredIndexWithoutPerformingOtherActions() throws Exception {
        MicrosegmentationAlertService service = new MicrosegmentationAlertService(documentStore, "alerts-test");
        Instant detectedAt = Instant.parse("2026-12-28T01:00:00Z");

        MicrosegmentationAlertResponse response = service.create(new MicrosegmentationAlertRequest(
                MicrosegmentationAlertType.POLICY_VIOLATION,
                MicrosegmentationAlertSeverity.HIGH,
                "Unexpected service connection",
                null,
                "worker-01",
                "192.0.2.10",
                "198.51.100.20",
                "TCP",
                null,
                5432,
                "deny-db-access",
                detectedAt,
                Map.of("externalEventId", "evt-123")));

        ArgumentCaptor<Map<String, Object>> document = ArgumentCaptor.forClass(Map.class);
        verify(documentStore).index(eq("alerts-test"), eq(response.id()), document.capture());
        assertThat(response.index()).isEqualTo("alerts-test");
        assertThat(document.getValue())
                .containsEntry("category", "MICROSEGMENTATION")
                .containsEntry("type", "POLICY_VIOLATION")
                .containsEntry("severity", "HIGH")
                .containsEntry("sourceIp", "192.0.2.10")
                .containsEntry("destinationPort", 5432)
                .containsEntry("policyName", "deny-db-access")
                .containsEntry("detectedAt", "2026-12-28T01:00:00Z");
    }
}
