package com.agentstudy.alert;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import com.agentstudy.common.elasticsearch.ElasticsearchDocument;
import com.agentstudy.common.elasticsearch.ElasticsearchDocumentStore;
import com.agentstudy.common.elasticsearch.ElasticsearchSearchResult;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** 执行告警索引查询、分页边界校验及 Elasticsearch 错误到 HTTP 状态的映射。 */
@Service
public class AlertService {

    private static final int MAX_RESULT_WINDOW = 10_000;

    private final ElasticsearchDocumentStore documentStore;
    private final String index;

    public AlertService(
            ElasticsearchDocumentStore documentStore,
            @Value("${alerts.index:alerts}") String index) {
        this.documentStore = documentStore;
        this.index = index;
    }

    /** 校验分页参数后搜索索引；查询故障映射为 HTTP 503。 */
    public AlertSearchResponse search(String queryText, int page, int size) {
        return search(queryText, null, page, size);
    }

    /** 分类筛选在 ES 分页前执行，保证各页面的总数及分页准确。 */
    public AlertSearchResponse search(String queryText, String category, int page, int size) {
        if (category != null && !List.of("INTRUSION", "VULNERABILITY", "MICROSEGMENTATION").contains(category)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported alert category");
        }
        if (page < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must not be negative");
        }
        if (size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Size must be between 1 and 100");
        }
        if (queryText != null && queryText.length() > 256) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Query must not exceed 256 characters");
        }
        long offset = (long) page * size;
        if (offset + size > MAX_RESULT_WINDOW) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Requested page exceeds Elasticsearch result window");
        }

        // Elasticsearch 的 from + size 受默认 10,000 条结果窗口约束。
        Query query = buildQuery(queryText);
        if (category != null) {
            Query textQuery = query;
            query = Query.of(builder -> builder.bool(bool -> bool
                    .must(textQuery)
                    .filter(filter -> filter.match(match -> match.field("category").query(category)))));
        }
        try {
            ElasticsearchSearchResult<Object> result =
                    documentStore.search(index, query, Object.class, (int) offset, size);
            List<AlertDocument> alerts = result.documents().stream()
                    .map(this::toAlertDocument)
                    .toList();
            return new AlertSearchResponse(alerts, result.totalHits(), page, size);
        } catch (IOException exception) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Unable to query Elasticsearch", exception);
        }
    }

    /** 读取单条告警；无效 ID、缺失文档和 ES 故障分别映射为对应 HTTP 错误。 */
    public AlertDocument findById(String id) {
        if (id == null || id.isBlank() || id.length() > 512) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Alert ID must contain 1 to 512 characters");
        }
        try {
            return documentStore.get(index, id, Object.class)
                    .map(this::toAlertDocument)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Alert not found"));
        } catch (IOException exception) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Unable to query Elasticsearch", exception);
        }
    }

    /** 未提供关键字时查询全部文档，否则使用 ES simple_query_string 搜索全部字段。 */
    private Query buildQuery(String queryText) {
        if (queryText == null || queryText.isBlank()) {
            return Query.of(query -> query.matchAll(matchAll -> matchAll));
        }
        return Query.of(query -> query.simpleQueryString(simpleQuery ->
                simpleQuery.query(queryText).fields("*")));
    }

    /** 将公共存储层文档包装为告警 API 的响应类型。 */
    private AlertDocument toAlertDocument(ElasticsearchDocument<Object> document) {
        return new AlertDocument(document.id(), document.source());
    }
}
