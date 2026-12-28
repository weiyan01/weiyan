package com.agentstudy.resource.host;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.hibernate.annotations.UuidGenerator;

/** 映射数据库中的主机资源记录，并在持久化生命周期维护时间戳。 */
@Entity
@Table(name = "hosts")
public class Host {

    @Id
    @GeneratedValue
    @UuidGenerator
    private UUID id;

    @Column(name = "hostname", nullable = false, unique = true, length = 255)
    private String hostname;

    @Column(name = "ip_address", nullable = false, length = 45)
    private String ipAddress;

    @Column(name = "operating_system", nullable = false, length = 100)
    private String operatingSystem;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Host() {
    }

    public Host(String hostname, String ipAddress, String operatingSystem, String status) {
        this.hostname = hostname;
        this.ipAddress = ipAddress;
        this.operatingSystem = operatingSystem;
        this.status = status;
    }

    /** 首次保存时统一初始化创建时间和更新时间。 */
    @PrePersist
    void setCreatedAndUpdatedAt() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    /** 更新主机信息时刷新更新时间，创建时间保持不变。 */
    @PreUpdate
    void setUpdatedAt() {
        updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getHostname() {
        return hostname;
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public String getOperatingSystem() {
        return operatingSystem;
    }

    public String getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    /** 用请求中的主机信息替换当前可变字段，时间戳由 JPA 生命周期回调维护。 */
    public void update(String hostname, String ipAddress, String operatingSystem, String status) {
        this.hostname = hostname;
        this.ipAddress = ipAddress;
        this.operatingSystem = operatingSystem;
        this.status = status;
    }
}
