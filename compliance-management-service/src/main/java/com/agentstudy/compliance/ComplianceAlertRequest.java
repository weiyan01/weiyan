package com.agentstudy.compliance;

import java.time.Instant;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 外部系统提交的合规告警数据；约束由 Bean Validation 在写入前执行。 */
public record ComplianceAlertRequest(
        @NotNull ComplianceAlertType type,
        @NotNull ComplianceAlertSeverity severity,
        @NotBlank @Size(max = 255) String title,
        @Size(max = 4000) String description,
        @Size(max = 255) String hostname,
        @Size(max = 45) String sourceIp,
        @Size(max = 45) String destinationIp,
        Instant detectedAt,
        @Size(max = 50) Map<@NotBlank @Size(max = 100) String, Object> details) {
}
