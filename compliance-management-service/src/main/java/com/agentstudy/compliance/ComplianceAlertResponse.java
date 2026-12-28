package com.agentstudy.compliance;

/** 合规告警写入成功后的文档 ID 和目标索引。 */
public record ComplianceAlertResponse(String id, String index) {
}
