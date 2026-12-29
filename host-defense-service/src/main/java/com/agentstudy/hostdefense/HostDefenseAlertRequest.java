package com.agentstudy.hostdefense;

import java.time.Instant;
import java.util.Arrays;
import java.util.Map;

import com.agentstudy.hostdefense.finding.HostDefenseItem;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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
        @Size(max = 50) Map<@NotBlank @Size(max = 100) String, Object> details,
        @NotNull HostDefenseItem findingType,
        @NotBlank @Size(max = 45) String hostIp,
        @NotNull @Valid Finding finding) {

    @AssertTrue(message = "finding must contain the required fields for findingType")
    public boolean isFindingComplete() {
        if (findingType == null || finding == null) return true;
        return switch (findingType) {
            case BRUTE_FORCE -> present(finding.sourceIp(), finding.serviceName()) && finding.attemptCount() != null;
            case ILLEGAL_IP_LOGIN -> present(finding.sourceIp());
            case ILLEGAL_ACCOUNT_LOGIN -> present(finding.accountName());
            case REVERSE_SHELL, BUFFER_OVERFLOW -> present(finding.processName());
            case ROOTKIT -> present(finding.rootkitName(), finding.rootkitType());
            case DDOS -> present(finding.attackType());
            case APPLICATION_WHITELIST -> present(finding.processName(), finding.action());
            case EXTERNAL_DEVICE -> present(finding.deviceType(), finding.action());
            case PING_ATTACK -> present(finding.action());
            case DISK_FORMAT -> present(finding.devicePath());
            case PROCESS_PROTECTION -> present(finding.protectedProcess(), finding.operation());
        };
    }

    private static boolean present(String... values) {
        return Arrays.stream(values).allMatch(value -> value != null && !value.isBlank());
    }

    public record Finding(
            @Size(max = 45) String sourceIp,
            @Size(max = 100) String serviceName,
            @Min(1) @Max(65535) Integer servicePort,
            @Size(max = 255) String accountName,
            @Min(1) Integer attemptCount,
            @Size(max = 64) String authType,
            @Size(max = 255) String ipLocation,
            @Size(max = 255) String accountReason,
            @Size(max = 255) String processName,
            @Min(0) Integer processId,
            @Size(max = 255) String parentProcess,
            @Size(max = 45) String remoteIp,
            @Min(1) @Max(65535) Integer remotePort,
            @Size(max = 2000) String commandLine,
            @Size(max = 255) String rootkitName,
            @Size(max = 64) String rootkitType,
            @Size(max = 512) String filePath,
            @Size(max = 255) String kernelModule,
            @Size(max = 64) String attackType,
            @Size(max = 16) String protocol,
            @Min(1) @Max(65535) Integer targetPort,
            @Min(0) Long packetsPerSecond,
            @DecimalMin("0.0") Double bandwidthMbps,
            @Size(max = 64) String fileHash,
            @Size(max = 255) String publisher,
            @Size(max = 32) String action,
            @Size(max = 64) String deviceType,
            @Size(max = 255) String deviceName,
            @Size(max = 128) String deviceId,
            @Size(max = 255) String mountPoint,
            @Size(max = 32) String icmpType,
            @Min(0) Integer packetSize,
            @Min(0) Long packetCount,
            @Min(0) Long thresholdPerSecond,
            @Size(max = 255) String targetModule,
            @Size(max = 64) String overflowTechnique,
            @Size(max = 255) String devicePath,
            @Size(max = 255) String protectedProcess,
            @Min(0) Integer protectedProcessId,
            @Size(max = 64) String operation) {
    }
}
