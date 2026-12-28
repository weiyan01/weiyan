package com.agentstudy.hostdefense;

/** 主机防御告警写入成功后的文档 ID 和目标索引。 */
public record HostDefenseAlertResponse(String id, String index) {
}
