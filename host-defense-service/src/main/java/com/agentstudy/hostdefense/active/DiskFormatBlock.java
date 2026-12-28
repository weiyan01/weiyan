package com.agentstudy.hostdefense.active;

import java.time.Instant;

import com.agentstudy.hostdefense.HostDefenseAlertSeverity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** 主机上被拦截的磁盘格式化操作。 */
@Entity
@Table(name = "disk_format_blocks", indexes = @Index(name = "idx_disk_format_blocks_host_ip", columnList = "host_ip"))
public class DiskFormatBlock extends HostActiveDefense {

    @Column(name = "device_path", nullable = false, length = 255)
    private String devicePath;

    @Column(name = "command_line", length = 2000)
    private String commandLine;

    @Column(name = "process_name", length = 255)
    private String processName;

    @Column(name = "account_name", length = 255)
    private String accountName;

    @Column(name = "description", length = 4000)
    private String description;

    protected DiskFormatBlock() {
    }

    public DiskFormatBlock(
            String hostIp,
            HostDefenseAlertSeverity severity,
            Instant detectedAt,
            String devicePath,
            String commandLine,
            String processName,
            String accountName,
            String description) {
        super(hostIp, severity, detectedAt);
        this.devicePath = devicePath;
        this.commandLine = commandLine;
        this.processName = processName;
        this.accountName = accountName;
        this.description = description;
    }

    public String getDevicePath() {
        return devicePath;
    }

    public String getCommandLine() {
        return commandLine;
    }

    public String getProcessName() {
        return processName;
    }

    public String getAccountName() {
        return accountName;
    }

    public String getDescription() {
        return description;
    }
}