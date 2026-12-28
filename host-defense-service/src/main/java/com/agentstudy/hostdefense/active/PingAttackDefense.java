package com.agentstudy.hostdefense.active;

import java.time.Instant;

import com.agentstudy.hostdefense.HostDefenseAlertSeverity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** 主机上被限速或丢弃的异常 ICMP 请求。 */
@Entity
@Table(name = "ping_attack_defenses", indexes = @Index(name = "idx_ping_attack_defenses_host_ip", columnList = "host_ip"))
public class PingAttackDefense extends HostActiveDefense {

    @Column(name = "source_ip", length = 45)
    private String sourceIp;

    @Column(name = "icmp_type", length = 32)
    private String icmpType;

    @Column(name = "packet_size")
    private Integer packetSize;

    @Column(name = "packet_count")
    private Long packetCount;

    @Column(name = "threshold_per_second")
    private Long thresholdPerSecond;

    @Column(name = "action", nullable = false, length = 32)
    private String action;

    @Column(name = "description", length = 4000)
    private String description;

    protected PingAttackDefense() {
    }

    public PingAttackDefense(
            String hostIp,
            HostDefenseAlertSeverity severity,
            Instant detectedAt,
            String sourceIp,
            String icmpType,
            Integer packetSize,
            Long packetCount,
            Long thresholdPerSecond,
            String action,
            String description) {
        super(hostIp, severity, detectedAt);
        this.sourceIp = sourceIp;
        this.icmpType = icmpType;
        this.packetSize = packetSize;
        this.packetCount = packetCount;
        this.thresholdPerSecond = thresholdPerSecond;
        this.action = action;
        this.description = description;
    }

    public String getSourceIp() {
        return sourceIp;
    }

    public String getIcmpType() {
        return icmpType;
    }

    public Integer getPacketSize() {
        return packetSize;
    }

    public Long getPacketCount() {
        return packetCount;
    }

    public Long getThresholdPerSecond() {
        return thresholdPerSecond;
    }

    public String getAction() {
        return action;
    }

    public String getDescription() {
        return description;
    }
}