package com.agentstudy.alert;

/** 告警查询 API 返回的 ES 文档，source 保留索引中的原始 JSON 内容。 */
public record AlertDocument(String id, Object source) {
}
