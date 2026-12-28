package com.agentstudy.hostdefense;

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

/** 将外部提供的主机防御告警规范化为共享索引文档并写入 Elasticsearch。 */
@Service
public class HostDefenseAlertService {

    private final ElasticsearchDocumentStore documentStore;
    private final String index;

    public HostDefenseAlertService(
            ElasticsearchDocumentStore documentStore,
            @Value("${alerts.index:alerts}") String index) {
        this.documentStore = documentStore;
        this.index = index;
    }

    /** 保存主机防御告警及时间元数据；Elasticsearch 故障映射为 HTTP 503。 */
    public HostDefenseAlertResponse create(HostDefenseAlertRequest request) {
        String id = UUID.randomUUID().toString();
        Instant now = Instant.now();
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("category", "VULNERABILITY");
        document.put("type", request.type().name());
        document.put("severity", request.severity().name());
        document.put("status", "OPEN");
        document.put("title", request.title());
        document.put("description", request.description());
        document.put("cveId", request.cveId());
        document.put("cvssScore", request.cvssScore());
        document.put("hostname", request.hostname());
        document.put("affectedComponent", request.affectedComponent());
        document.put("fixSuggestion", request.fixSuggestion());
        document.put("details", request.details() == null ? Map.of() : request.details());
        document.put("detectedAt", (request.discoveredAt() == null ? now : request.discoveredAt()).toString());
        document.put("createdAt", now.toString());
        // category/source 让告警查询服务可在同一索引中区分主机防御告警。
        document.put("source", "host-defense-service");

        try {
            documentStore.index(index, id, document);
        } catch (IOException exception) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Unable to write alert to Elasticsearch", exception);
        }
        return new HostDefenseAlertResponse(id, index);
    }
}
