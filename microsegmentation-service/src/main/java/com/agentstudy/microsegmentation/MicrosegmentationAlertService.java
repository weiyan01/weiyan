package com.agentstudy.microsegmentation;

import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import com.agentstudy.common.elasticsearch.ElasticsearchDocumentStore;
import com.agentstudy.microsegmentation.flow.MicrosegmentationFlow;
import com.agentstudy.microsegmentation.flow.MicrosegmentationFlowRepository;
import com.agentstudy.microsegmentation.policy.PolicyMatcher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** 将调用方提交的微隔离告警写入 PostgreSQL 明细与 Elasticsearch，并按启用策略标记阻断。 */
@Service
public class MicrosegmentationAlertService {

    private final ElasticsearchDocumentStore documentStore;
    private final MicrosegmentationFlowRepository flowRepository;
    private final PolicyMatcher policyMatcher;
    private final String index;

    public MicrosegmentationAlertService(
            ElasticsearchDocumentStore documentStore,
            MicrosegmentationFlowRepository flowRepository,
            PolicyMatcher policyMatcher,
            @Value("${alerts.index:alerts}") String index) {
        this.documentStore = documentStore;
        this.flowRepository = flowRepository;
        this.policyMatcher = policyMatcher;
        this.index = index;
    }

    /**
     * 先按主机 IP 落库流量明细，再写入配置索引；ES 故障时回滚明细并映射为 HTTP 503。
     * 明细与告警文档共用同一个 ID，便于按 ID 关联两种存储。
     */
    @Transactional
    public MicrosegmentationAlertResponse create(MicrosegmentationAlertRequest request) {
        Instant now = Instant.now();
        Instant detectedAt = request.detectedAt() == null ? now : request.detectedAt();
        MicrosegmentationFlow flow = persistFlow(request, detectedAt);
        String id = flow == null || flow.getId() == null ? UUID.randomUUID().toString() : flow.getId().toString();

        Map<String, Object> document = new LinkedHashMap<>();
        document.put("category", "MICROSEGMENTATION");
        document.put("type", request.type().name());
        document.put("severity", request.severity().name());
        document.put("status", flow == null ? "OPEN" : flow.getStatus().name());
        document.put("title", request.title());
        document.put("description", request.description());
        document.put("hostname", request.hostname());
        document.put("hostIp", flow == null ? null : flow.getHostIp());
        document.put("sourceIp", request.sourceIp());
        document.put("destinationIp", request.destinationIp());
        document.put("protocol", request.protocol());
        document.put("sourcePort", request.sourcePort());
        document.put("destinationPort", request.destinationPort());
        document.put("policyName", flow != null && flow.getPolicyName() != null
                ? flow.getPolicyName() : request.policyName());
        document.put("action", flow == null ? null : flow.getAction());
        document.put("details", request.details() == null ? Map.of() : request.details());
        document.put("detectedAt", detectedAt.toString());
        document.put("createdAt", now.toString());
        // 使用共享告警索引，通过分类和来源标记微隔离事件。
        document.put("source", "microsegmentation-service");

        try {
            documentStore.index(index, id, document);
        } catch (IOException exception) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Unable to write alert to Elasticsearch", exception);
        }
        return new MicrosegmentationAlertResponse(id, index);
    }

    /**
     * 来源与目的 IP 齐全时才落库明细；主机 IP 优先取请求中的 hostIp，缺省回退为来源 IP。
     * 缺少 IP 的告警只写入 Elasticsearch，保持既有调用方兼容。
     */
    private MicrosegmentationFlow persistFlow(MicrosegmentationAlertRequest request, Instant detectedAt) {
        String sourceIp = request.sourceIp();
        String destinationIp = request.destinationIp();
        if (sourceIp == null || sourceIp.isBlank() || destinationIp == null || destinationIp.isBlank()) {
            return null;
        }
        String hostIp = request.hostIp() == null || request.hostIp().isBlank() ? sourceIp : request.hostIp();
        MicrosegmentationFlow flow = new MicrosegmentationFlow(
                hostIp,
                request.severity(),
                detectedAt,
                request.type(),
                sourceIp,
                destinationIp,
                request.sourcePort(),
                request.destinationPort(),
                request.protocol(),
                null,
                request.policyName(),
                request.type() == MicrosegmentationAlertType.TRAFFIC_BLOCKED ? "BLOCKED" : null,
                request.description());
        if (request.type() == MicrosegmentationAlertType.TRAFFIC_BLOCKED) {
            flow.markBlocked();
        } else {
            markByEnabledPolicy(flow, sourceIp, destinationIp, request.destinationPort(), detectedAt);
        }
        return flowRepository.save(flow);
    }

    /**
     * 已启用策略命中黑名单，或白名单访问频次超限时，把该流量标记为 BLOCKED。
     * 停用的策略不参与匹配，因此只展示策略定义、不标记流量。
     */
    private void markByEnabledPolicy(
            MicrosegmentationFlow flow, String sourceIp, String destinationIp, Integer port, Instant at) {
        policyMatcher.denyMatch(sourceIp, destinationIp, port, at)
                .ifPresent(policy -> flow.markBlockedByPolicy(policy.getName()));
    }
}