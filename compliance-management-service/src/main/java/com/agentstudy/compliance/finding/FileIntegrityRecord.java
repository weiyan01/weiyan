package com.agentstudy.compliance.finding;

import java.time.Instant;

import com.agentstudy.compliance.ComplianceAlertSeverity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** 主机上被篡改或被新增、删除的文件完整性记录。 */
@Entity
@Table(name = "file_integrity_findings", indexes = @Index(name = "idx_file_integrity_findings_host_ip", columnList = "host_ip"))
public class FileIntegrityRecord extends HostFinding {

    @Column(name = "file_path", nullable = false, length = 512)
    private String filePath;

    @Column(name = "change_type", nullable = false, length = 32)
    private String changeType;

    @Column(name = "expected_hash", length = 64)
    private String expectedHash;

    @Column(name = "actual_hash", length = 64)
    private String actualHash;

    @Column(name = "description", length = 4000)
    private String description;

    protected FileIntegrityRecord() {
    }

    public FileIntegrityRecord(
            String hostIp,
            ComplianceAlertSeverity severity,
            Instant detectedAt,
            String filePath,
            String changeType,
            String expectedHash,
            String actualHash,
            String description) {
        super(hostIp, severity, detectedAt);
        this.filePath = filePath;
        this.changeType = changeType;
        this.expectedHash = expectedHash;
        this.actualHash = actualHash;
        this.description = description;
    }

    public String getFilePath() {
        return filePath;
    }

    public String getChangeType() {
        return changeType;
    }

    public String getExpectedHash() {
        return expectedHash;
    }

    public String getActualHash() {
        return actualHash;
    }

    public String getDescription() {
        return description;
    }
}