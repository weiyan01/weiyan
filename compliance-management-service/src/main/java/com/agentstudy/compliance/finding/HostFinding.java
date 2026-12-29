package com.agentstudy.compliance.finding;

import java.time.Instant;
import java.util.UUID;

import com.agentstudy.compliance.ComplianceAlertSeverity;
import jakarta.persistence.Column;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import org.hibernate.annotations.UuidGenerator;

/** 不合规记录的公共字段：所有明细表都以主机 IP 关联主机资源。 */
@MappedSuperclass
public abstract class HostFinding {

    @Id
    @GeneratedValue
    @UuidGenerator
    private UUID id;

    @Column(name = "observation_key", unique = true)
    private UUID observationKey;

    @Column(name = "host_ip", nullable = false, length = 45)
    private String hostIp;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, length = 16)
    private ComplianceAlertSeverity severity;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private FindingStatus status = FindingStatus.OPEN;

    @Column(name = "detected_at", nullable = false)
    private Instant detectedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected HostFinding() {
    }

    protected HostFinding(String hostIp, ComplianceAlertSeverity severity, Instant detectedAt) {
        this.hostIp = hostIp;
        this.severity = severity;
        this.detectedAt = detectedAt == null ? Instant.now() : detectedAt;
    }

    /** 首次保存时补齐检测时间与创建、更新时间。 */
    @PrePersist
    void initializeTimestamps() {
        Instant now = Instant.now();
        if (detectedAt == null) {
            detectedAt = now;
        }
        createdAt = now;
        updatedAt = now;
    }

    /** 记录变化时刷新更新时间，创建时间保持不变。 */
    @PreUpdate
    void refreshUpdatedAt() {
        updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getHostIp() {
        return hostIp;
    }

    public ComplianceAlertSeverity getSeverity() {
        return severity;
    }

    public FindingStatus getStatus() {
        return status;
    }

    public Instant getDetectedAt() {
        return detectedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void observe(UUID key, FindingStatus status, ComplianceAlertSeverity severity, Instant now) {
        this.observationKey = key;
        this.status = status;
        this.severity = severity;
        this.updatedAt = now;
    }
}