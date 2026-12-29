package com.agentstudy.microsegmentation;

import java.time.Instant;
import java.util.Map;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 外部系统提交的微隔离告警及可选网络流量、策略元数据。 */
public record MicrosegmentationAlertRequest(
        @NotNull MicrosegmentationAlertType type,
        @NotNull MicrosegmentationAlertSeverity severity,
        @NotBlank @Size(max = 255) String title,
        @Size(max = 4000) String description,
        @Size(max = 255) String hostname,
        @Size(max = 45) String sourceIp,
        @Size(max = 45) String destinationIp,
        @Size(max = 32) String protocol,
        @Min(1) @Max(65535) Integer sourcePort,
        @Min(1) @Max(65535) Integer destinationPort,
        @Size(max = 255) String policyName,
        Instant detectedAt,
        @Size(max = 50) Map<@NotBlank @Size(max = 100) String, Object> details,
        @Size(max = 45) String hostIp) {
}