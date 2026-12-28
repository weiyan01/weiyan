package com.agentstudy.hostdefense.active;

import java.time.Instant;

import com.agentstudy.hostdefense.HostDefenseAlertSeverity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** 主机上针对受保护进程的非法操作。 */
@Entity
@Table(name = "process_protection_events", indexes = @Index(name = "idx_process_protection_events_host_ip", columnList = "host_ip"))
public class ProcessProtectionEvent extends HostActiveDefense {

    @Column(name = "protected_process", nullable = false, length = 255)
    private String protectedProcess;

    @Column(name = "protected_process_id")
    private Integer protectedProcessId;

    @Column(name = "operation", nullable = false, length = 64)
    private String operation;

    @Column(name = "process_name", length = 255)
    private String processName;

    @Column(name = "process_id")
    private Integer processId;

    @Column(name = "description", length = 4000)
    private String description;

    protected ProcessProtectionEvent() {
    }

    public ProcessProtectionEvent(
            String hostIp,
            HostDefenseAlertSeverity severity,
            Instant detectedAt,
            String protectedProcess,
            Integer protectedProcessId,
            String operation,
            String processName,
            Integer processId,
            String description) {
        super(hostIp, severity, detectedAt);
        this.protectedProcess = protectedProcess;
        this.protectedProcessId = protectedProcessId;
        this.operation = operation;
        this.processName = processName;
        this.processId = processId;
        this.description = description;
    }

    public String getProtectedProcess() {
        return protectedProcess;
    }

    public Integer getProtectedProcessId() {
        return protectedProcessId;
    }

    public String getOperation() {
        return operation;
    }

    public String getProcessName() {
        return processName;
    }

    public Integer getProcessId() {
        return processId;
    }

    public String getDescription() {
        return description;
    }
}