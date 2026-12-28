package com.agentstudy.microsegmentation;

/** 微隔离告警写入成功后的文档 ID 和目标索引。 */
public record MicrosegmentationAlertResponse(String id, String index) {
}
