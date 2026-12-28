package com.agentstudy.common.elasticsearch;

import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch.core.SearchResponse;

/** 统一封装服务访问 Elasticsearch 文档所需的读写操作。 */
public class ElasticsearchDocumentStore {

    private final ElasticsearchClient client;

    public ElasticsearchDocumentStore(ElasticsearchClient client) {
        this.client = Objects.requireNonNull(client);
    }

    /** 分页搜索文档，并同时返回精确命中总数。 */
    public <T> ElasticsearchSearchResult<T> search(
            String index, Query query, Class<T> documentType, int from, int size) throws IOException {
        SearchResponse<T> response = client.search(request -> request
                        .index(index)
                        .query(query)
                        .from(from)
                        .size(size)
                        .trackTotalHits(track -> track.enabled(true)),
                documentType);

        if (response.hits().total() == null) {
            throw new IllegalStateException("Elasticsearch did not return total hit count");
        }
        // 保留 ES 返回的文档 ID，供上层 API 返回或后续按 ID 操作。
        List<ElasticsearchDocument<T>> documents = response.hits().hits().stream()
                .map(hit -> new ElasticsearchDocument<>(hit.id(), hit.source()))
                .toList();
        return new ElasticsearchSearchResult<>(response.hits().total().value(), documents);
    }

    /** 按索引和文档 ID 获取文档；不存在时返回空值。 */
    public <T> Optional<ElasticsearchDocument<T>> get(String index, String id, Class<T> documentType)
            throws IOException {
        var response = client.get(request -> request.index(index).id(id), documentType);
        if (!response.found()) {
            return Optional.empty();
        }
        return Optional.of(new ElasticsearchDocument<>(response.id(), response.source()));
    }

    /** 以指定 ID 将完整文档写入索引。 */
    public <T> void index(String index, String id, T document) throws IOException {
        client.index(request -> request.index(index).id(id).document(document));
    }

    /** 仅更新文档中提供的字段，不覆盖未提交的字段。 */
    public <T> void update(String index, String id, T partialDocument) throws IOException {
        client.update(request -> request.index(index).id(id).doc(partialDocument), Object.class);
    }

    /** 按索引和文档 ID 删除文档。 */
    public void delete(String index, String id) throws IOException {
        client.delete(request -> request.index(index).id(id));
    }
}
