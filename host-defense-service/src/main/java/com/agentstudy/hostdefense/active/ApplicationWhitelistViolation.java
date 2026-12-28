package com.agentstudy.hostdefense.active;

import java.time.Instant;

import com.agentstudy.hostdefense.HostDefenseAlertSeverity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** 主机上违反应用白名单策略的进程启动行为。 */
@Entity
@Table(name = "application_whitelist_violations", indexes = @Index(name = "idx_application_whitelist_violations_host_ip", columnList = "host_ip"))
public class ApplicationWhitelistViolation extends HostActiveDefense {

    @Column(name = "process_name", nullable = false, length = 255)
    private String processName;

    @Column(name = "file_path", length = 512)
    private String filePath;

    @Column(name = "file_hash", length = 64)
    private String fileHash;

    @Column(name = "publisher", length = 255)
    private String publisher;

    @Column(name = "action", nullable = false, length = 32)
    private String action;

    @Column(name = "description", length = 4000)
    private String description;

    protected ApplicationWhitelistViolation() {
    }

    public ApplicationWhitelistViolation(
            String hostIp,
            HostDefenseAlertSeverity severity,
            Instant detectedAt,
            String processName,
            String filePath,
            String fileHash,
            String publisher,
            String action,
            String description) {
        super(hostIp, severity, detectedAt);
        this.processName = processName;
        this.filePath = filePath;
        this.fileHash = fileHash;
        this.publisher = publisher;
        this.action = action;
        this.description = description;
    }

    public String getProcessName() {
        return processName;
    }

    public String getFilePath() {
        return filePath;
    }

    public String getFileHash() {
        return fileHash;
    }

    public String getPublisher() {
        return publisher;
    }

    public String getAction() {
        return action;
    }

    public String getDescription() {
        return description;
    }
}