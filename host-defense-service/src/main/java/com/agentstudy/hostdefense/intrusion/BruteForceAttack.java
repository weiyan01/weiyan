package com.agentstudy.hostdefense.intrusion;

import java.time.Instant;

import com.agentstudy.hostdefense.HostDefenseAlertSeverity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** 主机上被拦截或检测到的暴力破解行为。 */
@Entity
@Table(name = "brute_force_attacks", indexes = @Index(name = "idx_brute_force_attacks_host_ip", columnList = "host_ip"))
public class BruteForceAttack extends HostIntrusion {

    @Column(name = "source_ip", nullable = false, length = 45)
    private String sourceIp;

    @Column(name = "service_name", nullable = false, length = 100)
    private String serviceName;

    @Column(name = "service_port")
    private Integer servicePort;

    @Column(name = "target_account", length = 255)
    private String targetAccount;

    @Column(name = "attempt_count", nullable = false)
    private Integer attemptCount;

    @Column(name = "description", length = 4000)
    private String description;

    protected BruteForceAttack() {
    }

    public BruteForceAttack(
            String hostIp,
            HostDefenseAlertSeverity severity,
            Instant detectedAt,
            String sourceIp,
            String serviceName,
            Integer servicePort,
            String targetAccount,
            Integer attemptCount,
            String description) {
        super(hostIp, severity, detectedAt);
        this.sourceIp = sourceIp;
        this.serviceName = serviceName;
        this.servicePort = servicePort;
        this.targetAccount = targetAccount;
        this.attemptCount = attemptCount;
        this.description = description;
    }

    public String getSourceIp() {
        return sourceIp;
    }

    public String getServiceName() {
        return serviceName;
    }

    public Integer getServicePort() {
        return servicePort;
    }

    public String getTargetAccount() {
        return targetAccount;
    }

    public Integer getAttemptCount() {
        return attemptCount;
    }

    public String getDescription() {
        return description;
    }
}