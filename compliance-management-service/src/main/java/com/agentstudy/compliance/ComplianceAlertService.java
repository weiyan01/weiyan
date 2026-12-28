package com.agentstudy.compliance;

import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import com.agentstudy.common.elasticsearch.ElasticsearchDocumentStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** 将外部提供的合规告警规范化为共享索引文档并写入 Elasticsearch。 */
@Service
public class ComplianceAlertService {

    private final ElasticsearchDocumentStore documentStore;
    private final String index;

    public ComplianceAlertService(
            ElasticsearchDocumentStore documentStore,
            @Value("${alerts.index:alerts}") String index) {
        this.documentStore = documentStore;
        this.index = index;
    }

    /** 生成文档 ID 和时间元数据，写入告警索引；ES 故障映射为 HTTP 503。 */
    public ComplianceAlertResponse create(ComplianceAlertRequest request) {
        String id = UUID.randomUUID().toString();
        Instant now = Instant.now();
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("category", "INTRUSION");
        document.put("type", request.type().name());
        document.put("severity", request.severity().name());
        document.put("status", "OPEN");
        document.put("title", request.title());
        document.put("description", request.description());
        document.put("hostname", request.hostname());
        document.put("sourceIp", request.sourceIp());
        document.put("destinationIp", request.destinationIp());
        document.put("details", request.details() == null ? Map.of() : request.details());
        document.put("detectedAt", (request.detectedAt() == null ? now : request.detectedAt()).toString());
        document.put("createdAt", now.toString());
        // 所有告警写入统一索引，并使用 category/source 区分告警来源。
        document.put("source", "compliance-management-service");

        try {
            documentStore.index(index, id, document);
        } catch (IOException exception) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Unable to write alert to Elasticsearch", exception);
        }
        return new ComplianceAlertResponse(id, index);
    }
}
