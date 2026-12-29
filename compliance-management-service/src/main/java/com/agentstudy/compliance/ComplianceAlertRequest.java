package com.agentstudy.compliance;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.Map;

import com.agentstudy.compliance.finding.ComplianceItem;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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
        @Size(max = 50) Map<@NotBlank @Size(max = 100) String, Object> details,
        @NotNull ComplianceItem findingType,
        @NotBlank @Size(max = 45) String hostIp,
        @NotNull @Valid Finding finding) {

    @AssertTrue(message = "finding must contain the required fields for findingType")
    public boolean isFindingComplete() {
        if (findingType == null || finding == null) return true;
        return switch (findingType) {
            case VULNERABILITY -> true;
            case WEAK_PASSWORD -> present(finding.serviceName(), finding.accountName());
            case HIGH_RISK_PORT -> finding.port() != null && present(finding.protocol());
            case MALWARE -> present(finding.malwareName(), finding.malwareType());
            case FILE_INTEGRITY -> present(finding.filePath(), finding.changeType());
            case BASELINE -> present(finding.baselineName(), finding.checkItem(), finding.expectedValue());
        };
    }

    private static boolean present(String... values) {
        return Arrays.stream(values).allMatch(value -> value != null && !value.isBlank());
    }

    public record Finding(
            @Size(max = 100) String cveId,
            @DecimalMin("0.0") @DecimalMax("10.0") @Digits(integer = 2, fraction = 1) BigDecimal cvssScore,
            @Size(max = 255) String affectedComponent,
            @Size(max = 100) String serviceName,
            @Min(1) @Max(65535) Integer port,
            @Size(max = 16) String protocol,
            @Size(max = 255) String accountName,
            @Size(max = 255) String malwareName,
            @Size(max = 64) String malwareType,
            @Size(max = 512) String filePath,
            @Size(max = 64) String fileHash,
            @Size(max = 32) String changeType,
            @Size(max = 64) String expectedHash,
            @Size(max = 64) String actualHash,
            @Size(max = 255) String baselineName,
            @Size(max = 255) String checkItem,
            @Size(max = 512) String expectedValue,
            @Size(max = 512) String actualValue) {
    }
}
