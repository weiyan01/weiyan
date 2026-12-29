package com.agentstudy.microsegmentation.flow;

import java.time.Instant;

import com.agentstudy.microsegmentation.MicrosegmentationAlertSeverity;
import com.agentstudy.microsegmentation.MicrosegmentationAlertType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** 主机涉及的一条微隔离网络流量记录，以来源/目的 IP 与端口描述连接。 */
@Entity
@Table(name = "microsegmentation_flows", indexes = {
        @Index(name = "idx_microsegmentation_flows_host_ip", columnList = "host_ip"),
        @Index(name = "idx_microsegmentation_flows_endpoints", columnList = "source_ip, destination_ip")
})
public class MicrosegmentationFlow extends HostFlowRecord {

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 32)
    private MicrosegmentationAlertType eventType;

    @Column(name = "source_ip", nullable = false, length = 45)
    private String sourceIp;

    @Column(name = "destination_ip", nullable = false, length = 45)
    private String destinationIp;

    @Column(name = "source_port")
    private Integer sourcePort;

    @Column(name = "destination_port")
    private Integer destinationPort;

    @Column(name = "protocol", length = 32)
    private String protocol;

    @Column(name = "direction", length = 32)
    private String direction;

    @Column(name = "policy_name", length = 255)
    private String policyName;

    @Column(name = "action", length = 32)
    private String action;

    @Column(name = "description", length = 4000)
    private String description;

    protected MicrosegmentationFlow() {
    }

    public MicrosegmentationFlow(
            String hostIp,
            MicrosegmentationAlertSeverity severity,
            Instant detectedAt,
            MicrosegmentationAlertType eventType,
            String sourceIp,
            String destinationIp,
            Integer sourcePort,
            Integer destinationPort,
            String protocol,
            String direction,
            String policyName,
            String action,
            String description) {
        super(hostIp, severity, detectedAt);
        this.eventType = eventType;
        this.sourceIp = sourceIp;
        this.destinationIp = destinationIp;
        this.sourcePort = sourcePort;
        this.destinationPort = destinationPort;
        this.protocol = protocol;
        this.direction = direction;
        this.policyName = policyName;
        this.action = action;
        this.description = description;
    }

    public MicrosegmentationAlertType getEventType() {
        return eventType;
    }

    /** 命中启用的策略后标记为阻断，并记录命中的策略名与处置动作。 */
    public void markBlockedByPolicy(String policyName) {
        markBlocked();
        this.action = "BLOCKED";
        if (policyName != null && !policyName.isBlank()) {
            this.policyName = policyName;
        }
    }

    public String getSourceIp() {
        return sourceIp;
    }

    public String getDestinationIp() {
        return destinationIp;
    }

    public Integer getSourcePort() {
        return sourcePort;
    }

    public Integer getDestinationPort() {
        return destinationPort;
    }

    public String getProtocol() {
        return protocol;
    }

    public String getDirection() {
        return direction;
    }

    public String getPolicyName() {
        return policyName;
    }

    public String getAction() {
        return action;
    }

    public String getDescription() {
        return description;
    }
}