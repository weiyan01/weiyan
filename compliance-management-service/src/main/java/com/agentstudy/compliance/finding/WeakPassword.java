package com.agentstudy.compliance.finding;

import java.time.Instant;

import com.agentstudy.compliance.ComplianceAlertSeverity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** 主机上检测到的弱口令；只记录账号与服务信息，不保存口令明文或散列。 */
@Entity
@Table(name = "weak_passwords", indexes = @Index(name = "idx_weak_passwords_host_ip", columnList = "host_ip"))
public class WeakPassword extends HostFinding {

    @Column(name = "service_name", nullable = false, length = 100)
    private String serviceName;

    @Column(name = "service_port")
    private Integer servicePort;

    @Column(name = "account_name", nullable = false, length = 255)
    private String accountName;

    @Column(name = "risk_description", length = 4000)
    private String riskDescription;

    protected WeakPassword() {
    }

    public WeakPassword(
            String hostIp,
            ComplianceAlertSeverity severity,
            Instant detectedAt,
            String serviceName,
            Integer servicePort,
            String accountName,
            String riskDescription) {
        super(hostIp, severity, detectedAt);
        this.serviceName = serviceName;
        this.servicePort = servicePort;
        this.accountName = accountName;
        this.riskDescription = riskDescription;
    }

    public String getServiceName() {
        return serviceName;
    }

    public Integer getServicePort() {
        return servicePort;
    }

    public String getAccountName() {
        return accountName;
    }

    public String getRiskDescription() {
        return riskDescription;
    }
}