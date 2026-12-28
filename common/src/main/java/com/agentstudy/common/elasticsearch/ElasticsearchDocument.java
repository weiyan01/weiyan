package com.agentstudy.common.elasticsearch;

/** 将 Elasticsearch 文档 ID 与文档内容一并返回。 */
public record ElasticsearchDocument<T>(String id, T source) {
}
