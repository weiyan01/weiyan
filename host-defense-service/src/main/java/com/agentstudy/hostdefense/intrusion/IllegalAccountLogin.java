package com.agentstudy.hostdefense.intrusion;

import java.time.Instant;

import com.agentstudy.hostdefense.HostDefenseAlertSeverity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** 使用非法或未授权帐户的登录行为。 */
@Entity
@Table(name = "illegal_account_logins", indexes = @Index(name = "idx_illegal_account_logins_host_ip", columnList = "host_ip"))
public class IllegalAccountLogin extends HostIntrusion {

    @Column(name = "account_name", nullable = false, length = 255)
    private String accountName;

    @Column(name = "source_ip", length = 45)
    private String sourceIp;

    @Column(name = "auth_type", length = 64)
    private String authType;

    @Column(name = "account_reason", length = 255)
    private String accountReason;

    @Column(name = "description", length = 4000)
    private String description;

    protected IllegalAccountLogin() {
    }

    public IllegalAccountLogin(
            String hostIp,
            HostDefenseAlertSeverity severity,
            Instant detectedAt,
            String accountName,
            String sourceIp,
            String authType,
            String accountReason,
            String description) {
        super(hostIp, severity, detectedAt);
        this.accountName = accountName;
        this.sourceIp = sourceIp;
        this.authType = authType;
        this.accountReason = accountReason;
        this.description = description;
    }

    public String getAccountName() {
        return accountName;
    }

    public String getSourceIp() {
        return sourceIp;
    }

    public String getAuthType() {
        return authType;
    }

    public String getAccountReason() {
        return accountReason;
    }

    public String getDescription() {
        return description;
    }
}