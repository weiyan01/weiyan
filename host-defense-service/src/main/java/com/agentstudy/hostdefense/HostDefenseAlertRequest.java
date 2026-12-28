package com.agentstudy.hostdefense;

import java.time.Instant;
import java.util.Map;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 外部系统提交的主机防御告警；CVSS 分数及 CVE 编号在入库前校验。 */
public record HostDefenseAlertRequest(
        @NotNull HostDefenseAlertType type,
        @NotNull HostDefenseAlertSeverity severity,
        @NotBlank @Size(max = 255) String title,
        @Size(max = 4000) String description,
        @Pattern(regexp = "CVE-\\d{4}-\\d{4,}", message = "must look like CVE-2024-12345") String cveId,
        @DecimalMin("0.0") @DecimalMax("10.0") Double cvssScore,
        @Size(max = 255) String hostname,
        @Size(max = 255) String affectedComponent,
        @Size(max = 2000) String fixSuggestion,
        Instant discoveredAt,
        @Size(max = 50) Map<@NotBlank @Size(max = 100) String, Object> details) {
}
