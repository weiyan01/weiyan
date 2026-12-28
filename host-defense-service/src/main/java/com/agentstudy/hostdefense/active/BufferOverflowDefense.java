package com.agentstudy.hostdefense.active;

import java.time.Instant;

import com.agentstudy.hostdefense.HostDefenseAlertSeverity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** 主机上被阻断的缓冲区溢出利用行为。 */
@Entity
@Table(name = "buffer_overflow_defenses", indexes = @Index(name = "idx_buffer_overflow_defenses_host_ip", columnList = "host_ip"))
public class BufferOverflowDefense extends HostActiveDefense {

    @Column(name = "process_name", nullable = false, length = 255)
    private String processName;

    @Column(name = "process_id")
    private Integer processId;

    @Column(name = "target_module", length = 255)
    private String targetModule;

    @Column(name = "overflow_technique", length = 64)
    private String overflowTechnique;

    @Column(name = "description", length = 4000)
    private String description;

    protected BufferOverflowDefense() {
    }

    public BufferOverflowDefense(
            String hostIp,
            HostDefenseAlertSeverity severity,
            Instant detectedAt,
            String processName,
            Integer processId,
            String targetModule,
            String overflowTechnique,
            String description) {
        super(hostIp, severity, detectedAt);
        this.processName = processName;
        this.processId = processId;
        this.targetModule = targetModule;
        this.overflowTechnique = overflowTechnique;
        this.description = description;
    }

    public String getProcessName() {
        return processName;
    }

    public Integer getProcessId() {
        return processId;
    }

    public String getTargetModule() {
        return targetModule;
    }

    public String getOverflowTechnique() {
        return overflowTechnique;
    }

    public String getDescription() {
        return description;
    }
}