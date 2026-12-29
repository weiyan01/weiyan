package com.agentstudy.microsegmentation.policy;

import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.UuidGenerator;

/**
 * 一条微隔离策略：源与目的可以是 IP 或主机分组，规则为端口或服务名，
 * 可选生效时间段与访问频次上限。实体只描述策略，不执行网络处置。
 */
@Entity
@Table(name = "microsegmentation_policies", uniqueConstraints = {
        @UniqueConstraint(name = "uk_microsegmentation_policies_name", columnNames = "name")
})
public class MicrosegmentationPolicy {

    @Id
    @GeneratedValue
    @UuidGenerator
    private UUID id;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "policy_type", nullable = false, length = 16)
    private PolicyType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 16)
    private PolicyEndpointType sourceType;

    @Column(name = "source_value", nullable = false, length = 100)
    private String sourceValue;

    @Enumerated(EnumType.STRING)
    @Column(name = "destination_type", nullable = false, length = 16)
    private PolicyEndpointType destinationType;

    @Column(name = "destination_value", nullable = false, length = 100)
    private String destinationValue;

    /** 规则使用服务名时保存 NetworkService 的枚举名，与 port 互斥。 */
    @Column(name = "service_name", length = 64)
    private String serviceName;

    @Column(name = "destination_port")
    private Integer port;

    /** 每日生效时间段；为空表示全天生效，起止相等会被请求校验拒绝。 */
    @Column(name = "active_from")
    private LocalTime activeFrom;

    @Column(name = "active_to")
    private LocalTime activeTo;

    @Column(name = "frequency_limit")
    private Integer frequencyLimit;

    @Column(name = "frequency_window_seconds")
    private Integer frequencyWindowSeconds;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    @Column(name = "description", length = 1000)
    private String description;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MicrosegmentationPolicy() {
    }

    public MicrosegmentationPolicy(
            String name,
            PolicyType type,
            PolicyEndpointType sourceType,
            String sourceValue,
            PolicyEndpointType destinationType,
            String destinationValue,
            String serviceName,
            Integer port,
            LocalTime activeFrom,
            LocalTime activeTo,
            Integer frequencyLimit,
            Integer frequencyWindowSeconds,
            boolean enabled,
            String description) {
        this.name = name;
        this.type = type;
        this.sourceType = sourceType;
        this.sourceValue = sourceValue;
        this.destinationType = destinationType;
        this.destinationValue = destinationValue;
        this.serviceName = serviceName;
        this.port = port;
        this.activeFrom = activeFrom;
        this.activeTo = activeTo;
        this.frequencyLimit = frequencyLimit;
        this.frequencyWindowSeconds = frequencyWindowSeconds;
        this.enabled = enabled;
        this.description = description;
    }

    @PrePersist
    void initializeTimestamps() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void refreshUpdatedAt() {
        updatedAt = Instant.now();
    }

    /** 用请求中的新值替换全部可变字段，时间戳由 JPA 生命周期回调维护。 */
    public void update(
            String name,
            PolicyType type,
            PolicyEndpointType sourceType,
            String sourceValue,
            PolicyEndpointType destinationType,
            String destinationValue,
            String serviceName,
            Integer port,
            LocalTime activeFrom,
            LocalTime activeTo,
            Integer frequencyLimit,
            Integer frequencyWindowSeconds,
            boolean enabled,
            String description) {
        this.name = name;
        this.type = type;
        this.sourceType = sourceType;
        this.sourceValue = sourceValue;
        this.destinationType = destinationType;
        this.destinationValue = destinationValue;
        this.serviceName = serviceName;
        this.port = port;
        this.activeFrom = activeFrom;
        this.activeTo = activeTo;
        this.frequencyLimit = frequencyLimit;
        this.frequencyWindowSeconds = frequencyWindowSeconds;
        this.enabled = enabled;
        this.description = description;
    }

    /** 规则实际比较的端口：服务名按目录换算，端口规则直接返回。 */
    public Integer rulePort() {
        if (serviceName == null) {
            return port;
        }
        return NetworkService.valueOf(serviceName).port();
    }

    /** 启用时策略参与流量匹配并标记阻断，停用时只保留策略定义。 */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public PolicyType getType() {
        return type;
    }

    public PolicyEndpointType getSourceType() {
        return sourceType;
    }

    public String getSourceValue() {
        return sourceValue;
    }

    public PolicyEndpointType getDestinationType() {
        return destinationType;
    }

    public String getDestinationValue() {
        return destinationValue;
    }

    public String getServiceName() {
        return serviceName;
    }

    public Integer getPort() {
        return port;
    }

    public LocalTime getActiveFrom() {
        return activeFrom;
    }

    public LocalTime getActiveTo() {
        return activeTo;
    }

    public Integer getFrequencyLimit() {
        return frequencyLimit;
    }

    public Integer getFrequencyWindowSeconds() {
        return frequencyWindowSeconds;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public String getDescription() {
        return description;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}