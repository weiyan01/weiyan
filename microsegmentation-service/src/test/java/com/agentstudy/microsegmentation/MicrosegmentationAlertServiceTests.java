package com.agentstudy.microsegmentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.agentstudy.common.elasticsearch.ElasticsearchDocumentStore;
import com.agentstudy.microsegmentation.flow.FlowStatus;
import com.agentstudy.microsegmentation.flow.MicrosegmentationFlow;
import com.agentstudy.microsegmentation.flow.MicrosegmentationFlowRepository;
import com.agentstudy.microsegmentation.policy.MicrosegmentationPolicy;
import com.agentstudy.microsegmentation.policy.MicrosegmentationPolicyRepository;
import com.agentstudy.microsegmentation.policy.PolicyEndpointType;
import com.agentstudy.microsegmentation.policy.PolicyMatcher;
import com.agentstudy.microsegmentation.policy.PolicyType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;

/** 使用 mock 存储验证微隔离服务同时落库流量明细、提交告警文档，并按启用策略标记阻断。 */
@ExtendWith(MockitoExtension.class)
class MicrosegmentationAlertServiceTests {

    @Mock
    private ElasticsearchDocumentStore documentStore;

    @Mock
    private MicrosegmentationFlowRepository flowRepository;

    @Mock
    private MicrosegmentationPolicyRepository policyRepository;

    @Mock
    private JdbcTemplate jdbc;

    /** 验证网络流量和策略元数据被写入配置索引，并按主机 IP 落库明细。 */
    @Test
    @SuppressWarnings("unchecked")
    void writesAlertDataToConfiguredIndexAndPersistsFlow() throws Exception {
        MicrosegmentationAlertService service = service(List.of());
        Instant detectedAt = Instant.parse("2026-12-28T01:00:00Z");
        when(flowRepository.save(any(MicrosegmentationFlow.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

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
                Map.of("externalEventId", "evt-123"),
                null));

        ArgumentCaptor<Map<String, Object>> document = ArgumentCaptor.forClass(Map.class);
        verify(documentStore).index(eq("alerts-test"), eq(response.id()), document.capture());
        assertThat(response.index()).isEqualTo("alerts-test");
        assertThat(document.getValue())
                .containsEntry("category", "MICROSEGMENTATION")
                .containsEntry("type", "POLICY_VIOLATION")
                .containsEntry("severity", "HIGH")
                .containsEntry("status", "OPEN")
                .containsEntry("hostIp", "192.0.2.10")
                .containsEntry("sourceIp", "192.0.2.10")
                .containsEntry("destinationPort", 5432)
                .containsEntry("policyName", "deny-db-access")
                .containsEntry("detectedAt", "2026-12-28T01:00:00Z");

        ArgumentCaptor<MicrosegmentationFlow> flow = ArgumentCaptor.forClass(MicrosegmentationFlow.class);
        verify(flowRepository).save(flow.capture());
        assertThat(flow.getValue().getHostIp()).isEqualTo("192.0.2.10");
        assertThat(flow.getValue().getSourceIp()).isEqualTo("192.0.2.10");
        assertThat(flow.getValue().getDestinationIp()).isEqualTo("198.51.100.20");
        assertThat(flow.getValue().getDestinationPort()).isEqualTo(5432);
        assertThat(flow.getValue().getStatus()).isEqualTo(FlowStatus.OPEN);
    }

    /** 验证缺少来源或目的 IP 的告警只写入索引，不落库明细。 */
    @Test
    @SuppressWarnings("unchecked")
    void skipsFlowPersistenceWithoutBothEndpoints() throws Exception {
        MicrosegmentationAlertService service = service(List.of());

        service.create(new MicrosegmentationAlertRequest(
                MicrosegmentationAlertType.OTHER,
                MicrosegmentationAlertSeverity.LOW,
                "Missing endpoints",
                null,
                "worker-01",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                Map.of(),
                null));

        verify(documentStore).index(eq("alerts-test"), any(), any());
        verify(flowRepository, org.mockito.Mockito.never()).save(any(MicrosegmentationFlow.class));
    }

    /** 验证启用策略命中后，流量明细与告警文档都标记为 BLOCKED，并记录命中的策略名。 */
    @Test
    @SuppressWarnings("unchecked")
    void marksIncomingFlowBlockedWhenAnEnabledPolicyMatches() throws Exception {
        MicrosegmentationAlertService service = service(List.of(new MicrosegmentationPolicy(
                "deny-lms-to-jwgl", PolicyType.BLACKLIST,
                PolicyEndpointType.IP, "10.20.10.11",
                PolicyEndpointType.IP, "10.20.11.11",
                "HTTPS", null, null, null, null, null, true, "教学平台禁止访问教务系统")));
        when(flowRepository.save(any(MicrosegmentationFlow.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        MicrosegmentationAlertResponse response = service.create(alertRequest(
                "10.20.10.11", "10.20.11.11", 443, null));

        ArgumentCaptor<MicrosegmentationFlow> flow = ArgumentCaptor.forClass(MicrosegmentationFlow.class);
        verify(flowRepository).save(flow.capture());
        assertThat(flow.getValue().getStatus()).isEqualTo(FlowStatus.BLOCKED);
        assertThat(flow.getValue().getAction()).isEqualTo("BLOCKED");
        assertThat(flow.getValue().getPolicyName()).isEqualTo("deny-lms-to-jwgl");

        ArgumentCaptor<Map<String, Object>> document = ArgumentCaptor.forClass(Map.class);
        verify(documentStore).index(eq("alerts-test"), eq(response.id()), document.capture());
        assertThat(document.getValue())
                .containsEntry("status", "BLOCKED")
                .containsEntry("action", "BLOCKED")
                .containsEntry("policyName", "deny-lms-to-jwgl");
    }

    /** 验证停用的策略只展示定义，不参与匹配，流量保持 OPEN。 */
    @Test
    @SuppressWarnings("unchecked")
    void leavesFlowOpenWhenTheMatchingPolicyIsDisabled() throws Exception {
        MicrosegmentationAlertService service = service(List.of(new MicrosegmentationPolicy(
                "deny-lms-to-jwgl", PolicyType.BLACKLIST,
                PolicyEndpointType.IP, "10.20.10.11",
                PolicyEndpointType.IP, "10.20.11.11",
                null, 443, null, null, null, null, false, null)));
        when(flowRepository.save(any(MicrosegmentationFlow.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.create(alertRequest("10.20.10.11", "10.20.11.11", 443, null));

        ArgumentCaptor<MicrosegmentationFlow> flow = ArgumentCaptor.forClass(MicrosegmentationFlow.class);
        verify(flowRepository).save(flow.capture());
        assertThat(flow.getValue().getStatus()).isEqualTo(FlowStatus.OPEN);
        assertThat(flow.getValue().getAction()).isNull();
    }

    /** 验证白名单访问频次达到上限时，后续流量被标记为阻断。 */
    @Test
    @SuppressWarnings("unchecked")
    void marksFlowBlockedWhenAWhitelistFrequencyLimitIsReached() throws Exception {
        MicrosegmentationAlertService service = service(List.of(new MicrosegmentationPolicy(
                "allow-lms-to-jwgl", PolicyType.WHITELIST,
                PolicyEndpointType.IP, "10.20.10.11",
                PolicyEndpointType.IP, "10.20.11.11",
                "HTTPS", null, null, null, 5, 3600, true, null)));
        when(flowRepository.save(any(MicrosegmentationFlow.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(flowRepository
                .countBySourceIpAndDestinationIpAndDestinationPortAndDetectedAtBetween(
                        any(), any(), any(), any(), any()))
                .thenReturn(5L);

        service.create(alertRequest("10.20.10.11", "10.20.11.11", 443, null));

        ArgumentCaptor<MicrosegmentationFlow> flow = ArgumentCaptor.forClass(MicrosegmentationFlow.class);
        verify(flowRepository).save(flow.capture());
        assertThat(flow.getValue().getStatus()).isEqualTo(FlowStatus.BLOCKED);
        assertThat(flow.getValue().getPolicyName()).isEqualTo("allow-lms-to-jwgl");
    }

    /** 验证流量未命中任何启用策略时保持 OPEN，只展示不标记。 */
    @Test
    @SuppressWarnings("unchecked")
    void leavesFlowOpenWhenNoPolicyMatches() throws Exception {
        MicrosegmentationAlertService service = service(List.of(new MicrosegmentationPolicy(
                "deny-lms-to-jwgl", PolicyType.BLACKLIST,
                PolicyEndpointType.IP, "10.20.10.11",
                PolicyEndpointType.IP, "10.20.11.11",
                null, 8443, null, null, null, null, true, null)));
        when(flowRepository.save(any(MicrosegmentationFlow.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.create(alertRequest("10.20.10.11", "10.20.11.11", 443, null));

        ArgumentCaptor<MicrosegmentationFlow> flow = ArgumentCaptor.forClass(MicrosegmentationFlow.class);
        verify(flowRepository).save(flow.capture());
        assertThat(flow.getValue().getStatus()).isEqualTo(FlowStatus.OPEN);
    }

    private MicrosegmentationAlertService service(List<MicrosegmentationPolicy> policies) {
        lenient().when(policyRepository.findAll(any(Sort.class))).thenReturn(policies);
        PolicyMatcher matcher = new PolicyMatcher(policyRepository, flowRepository, jdbc);
        return new MicrosegmentationAlertService(documentStore, flowRepository, matcher, "alerts-test");
    }

    private static MicrosegmentationAlertRequest alertRequest(
            String sourceIp, String destinationIp, Integer destinationPort, String policyName) {
        return new MicrosegmentationAlertRequest(
                MicrosegmentationAlertType.POLICY_VIOLATION,
                MicrosegmentationAlertSeverity.HIGH,
                "Unexpected service connection",
                null,
                "lms-web01",
                sourceIp,
                destinationIp,
                "TCP",
                null,
                destinationPort,
                policyName,
                Instant.parse("2026-12-28T01:00:00Z"),
                Map.of(),
                null);
    }
}