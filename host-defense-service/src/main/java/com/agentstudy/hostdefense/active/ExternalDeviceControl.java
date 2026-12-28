package com.agentstudy.hostdefense.active;

import java.time.Instant;

import com.agentstudy.hostdefense.HostDefenseAlertSeverity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** 主机上被管控的外接设备接入行为。 */
@Entity
@Table(name = "external_device_controls", indexes = @Index(name = "idx_external_device_controls_host_ip", columnList = "host_ip"))
public class ExternalDeviceControl extends HostActiveDefense {

    @Column(name = "device_type", nullable = false, length = 64)
    private String deviceType;

    @Column(name = "device_name", length = 255)
    private String deviceName;

    @Column(name = "device_id", length = 128)
    private String deviceId;

    @Column(name = "mount_point", length = 255)
    private String mountPoint;

    @Column(name = "account_name", length = 255)
    private String accountName;

    @Column(name = "action", nullable = false, length = 32)
    private String action;

    @Column(name = "description", length = 4000)
    private String description;

    protected ExternalDeviceControl() {
    }

    public ExternalDeviceControl(
            String hostIp,
            HostDefenseAlertSeverity severity,
            Instant detectedAt,
            String deviceType,
            String deviceName,
            String deviceId,
            String mountPoint,
            String accountName,
            String action,
            String description) {
        super(hostIp, severity, detectedAt);
        this.deviceType = deviceType;
        this.deviceName = deviceName;
        this.deviceId = deviceId;
        this.mountPoint = mountPoint;
        this.accountName = accountName;
        this.action = action;
        this.description = description;
    }

    public String getDeviceType() {
        return deviceType;
    }

    public String getDeviceName() {
        return deviceName;
    }

    public String getDeviceId() {
        return deviceId;
    }

    public String getMountPoint() {
        return mountPoint;
    }

    public String getAccountName() {
        return accountName;
    }

    public String getAction() {
        return action;
    }

    public String getDescription() {
        return description;
    }
}