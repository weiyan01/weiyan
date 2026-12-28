package com.agentstudy.hostdefense.active;

import java.time.Instant;

import com.agentstudy.hostdefense.HostDefenseAlertSeverity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** 主机上被识别并处置的 DDoS 攻击流量。 */
@Entity
@Table(name = "ddos_attack_defenses", indexes = @Index(name = "idx_ddos_attack_defenses_host_ip", columnList = "host_ip"))
public class DdosAttackDefense extends HostActiveDefense {

    @Column(name = "source_ip", length = 45)
    private String sourceIp;

    @Column(name = "attack_type", nullable = false, length = 64)
    private String attackType;

    @Column(name = "protocol", length = 16)
    private String protocol;

    @Column(name = "target_port")
    private Integer targetPort;

    @Column(name = "packets_per_second")
    private Long packetsPerSecond;

    @Column(name = "bandwidth_mbps")
    private Double bandwidthMbps;

    @Column(name = "description", length = 4000)
    private String description;

    protected DdosAttackDefense() {
    }

    public DdosAttackDefense(
            String hostIp,
            HostDefenseAlertSeverity severity,
            Instant detectedAt,
            String sourceIp,
            String attackType,
            String protocol,
            Integer targetPort,
            Long packetsPerSecond,
            Double bandwidthMbps,
            String description) {
        super(hostIp, severity, detectedAt);
        this.sourceIp = sourceIp;
        this.attackType = attackType;
        this.protocol = protocol;
        this.targetPort = targetPort;
        this.packetsPerSecond = packetsPerSecond;
        this.bandwidthMbps = bandwidthMbps;
        this.description = description;
    }

    public String getSourceIp() {
        return sourceIp;
    }

    public String getAttackType() {
        return attackType;
    }

    public String getProtocol() {
        return protocol;
    }

    public Integer getTargetPort() {
        return targetPort;
    }

    public Long getPacketsPerSecond() {
        return packetsPerSecond;
    }

    public Double getBandwidthMbps() {
        return bandwidthMbps;
    }

    public String getDescription() {
        return description;
    }
}