package com.agentstudy.microsegmentation;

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

/** 将调用方提交的微隔离告警写入 Elasticsearch，不执行隔离或策略操作。 */
@Service
public class MicrosegmentationAlertService {

    private final ElasticsearchDocumentStore documentStore;
    private final String index;

    public MicrosegmentationAlertService(
            ElasticsearchDocumentStore documentStore,
            @Value("${alerts.index:alerts}") String index) {
        this.documentStore = documentStore;
        this.index = index;
    }

    /** 组装公共告警字段和流量元数据后写入配置索引；ES 故障映射为 HTTP 503。 */
    public MicrosegmentationAlertResponse create(MicrosegmentationAlertRequest request) {
        String id = UUID.randomUUID().toString();
        Instant now = Instant.now();
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("category", "MICROSEGMENTATION");
        document.put("type", request.type().name());
        document.put("severity", request.severity().name());
        document.put("status", "OPEN");
        document.put("title", request.title());
        document.put("description", request.description());
        document.put("hostname", request.hostname());
        document.put("sourceIp", request.sourceIp());
        document.put("destinationIp", request.destinationIp());
        document.put("protocol", request.protocol());
        document.put("sourcePort", request.sourcePort());
        document.put("destinationPort", request.destinationPort());
        document.put("policyName", request.policyName());
        document.put("details", request.details() == null ? Map.of() : request.details());
        document.put("detectedAt", (request.detectedAt() == null ? now : request.detectedAt()).toString());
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
}
