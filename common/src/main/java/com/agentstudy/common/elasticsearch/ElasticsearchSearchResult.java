package com.agentstudy.common.elasticsearch;

import java.util.List;

/** 保存一次 ES 搜索的命中总数及当前页文档。 */
public record ElasticsearchSearchResult<T>(
        long totalHits,
        List<ElasticsearchDocument<T>> documents) {

    public ElasticsearchSearchResult {
        // 防止调用方修改搜索结果中的文档列表。
        documents = List.copyOf(documents);
    }
}
