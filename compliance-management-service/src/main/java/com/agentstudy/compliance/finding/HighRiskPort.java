package com.agentstudy.compliance.finding;

import java.time.Instant;

import com.agentstudy.compliance.ComplianceAlertSeverity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** 主机上对外开放的高危端口。 */
@Entity
@Table(name = "high_risk_ports", indexes = @Index(name = "idx_high_risk_ports_host_ip", columnList = "host_ip"))
public class HighRiskPort extends HostFinding {

    @Column(name = "port", nullable = false)
    private Integer port;

    @Column(name = "protocol", nullable = false, length = 16)
    private String protocol;

    @Column(name = "service_name", length = 100)
    private String serviceName;

    @Column(name = "risk_description", length = 4000)
    private String riskDescription;

    protected HighRiskPort() {
    }

    public HighRiskPort(
            String hostIp,
            ComplianceAlertSeverity severity,
            Instant detectedAt,
            Integer port,
            String protocol,
            String serviceName,
            String riskDescription) {
        super(hostIp, severity, detectedAt);
        this.port = port;
        this.protocol = protocol;
        this.serviceName = serviceName;
        this.riskDescription = riskDescription;
    }

    public Integer getPort() {
        return port;
    }

    public String getProtocol() {
        return protocol;
    }

    public String getServiceName() {
        return serviceName;
    }

    public String getRiskDescription() {
        return riskDescription;
    }
}