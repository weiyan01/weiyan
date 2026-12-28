package com.agentstudy.hostdefense.intrusion;

import java.time.Instant;

import com.agentstudy.hostdefense.HostDefenseAlertSeverity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** 来自非法 IP 地址段的登录尝试。 */
@Entity
@Table(name = "illegal_ip_logins", indexes = @Index(name = "idx_illegal_ip_logins_host_ip", columnList = "host_ip"))
public class IllegalIpLogin extends HostIntrusion {

    @Column(name = "source_ip", nullable = false, length = 45)
    private String sourceIp;

    @Column(name = "account_name", length = 255)
    private String accountName;

    @Column(name = "auth_type", length = 64)
    private String authType;

    @Column(name = "ip_location", length = 255)
    private String ipLocation;

    @Column(name = "description", length = 4000)
    private String description;

    protected IllegalIpLogin() {
    }

    public IllegalIpLogin(
            String hostIp,
            HostDefenseAlertSeverity severity,
            Instant detectedAt,
            String sourceIp,
            String accountName,
            String authType,
            String ipLocation,
            String description) {
        super(hostIp, severity, detectedAt);
        this.sourceIp = sourceIp;
        this.accountName = accountName;
        this.authType = authType;
        this.ipLocation = ipLocation;
        this.description = description;
    }

    public String getSourceIp() {
        return sourceIp;
    }

    public String getAccountName() {
        return accountName;
    }

    public String getAuthType() {
        return authType;
    }

    public String getIpLocation() {
        return ipLocation;
    }

    public String getDescription() {
        return description;
    }
}