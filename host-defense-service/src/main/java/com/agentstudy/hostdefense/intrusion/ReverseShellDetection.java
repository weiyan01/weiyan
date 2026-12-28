package com.agentstudy.hostdefense.intrusion;

import java.time.Instant;

import com.agentstudy.hostdefense.HostDefenseAlertSeverity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** 主机上被阻断的反向连接（反弹 shell）行为。 */
@Entity
@Table(name = "reverse_shell_detections", indexes = @Index(name = "idx_reverse_shell_detections_host_ip", columnList = "host_ip"))
public class ReverseShellDetection extends HostIntrusion {

    @Column(name = "process_name", nullable = false, length = 255)
    private String processName;

    @Column(name = "process_id")
    private Integer processId;

    @Column(name = "parent_process", length = 255)
    private String parentProcess;

    @Column(name = "remote_ip", length = 45)
    private String remoteIp;

    @Column(name = "remote_port")
    private Integer remotePort;

    @Column(name = "command_line", length = 2000)
    private String commandLine;

    @Column(name = "description", length = 4000)
    private String description;

    protected ReverseShellDetection() {
    }

    public ReverseShellDetection(
            String hostIp,
            HostDefenseAlertSeverity severity,
            Instant detectedAt,
            String processName,
            Integer processId,
            String parentProcess,
            String remoteIp,
            Integer remotePort,
            String commandLine,
            String description) {
        super(hostIp, severity, detectedAt);
        this.processName = processName;
        this.processId = processId;
        this.parentProcess = parentProcess;
        this.remoteIp = remoteIp;
        this.remotePort = remotePort;
        this.commandLine = commandLine;
        this.description = description;
    }

    public String getProcessName() {
        return processName;
    }

    public Integer getProcessId() {
        return processId;
    }

    public String getParentProcess() {
        return parentProcess;
    }

    public String getRemoteIp() {
        return remoteIp;
    }

    public Integer getRemotePort() {
        return remotePort;
    }

    public String getCommandLine() {
        return commandLine;
    }

    public String getDescription() {
        return description;
    }
}