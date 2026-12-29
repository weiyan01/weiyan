package com.agentstudy.resource.host;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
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

    /** 标签在数据库中的分隔符，一个主机可包含多个标签。 */
    public static final String TAG_SEPARATOR = ";";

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

    /** 主机所属分组；group 是 SQL 保留字，列名使用 host_group。 */
    @Column(name = "host_group", length = 100)
    private String hostGroup;

    /** 多个标签以分号拼接存储，读写时由 getTags/serializeTags 与列表互转。 */
    @Column(name = "tags", length = 2000)
    private String tags;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Host() {
    }

    public Host(
            String hostname,
            String ipAddress,
            String operatingSystem,
            String status,
            String hostGroup,
            List<String> tags) {
        this.hostname = hostname;
        this.ipAddress = ipAddress;
        this.operatingSystem = operatingSystem;
        this.status = status;
        this.hostGroup = hostGroup;
        this.tags = serializeTags(tags);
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

    public String getHostGroup() {
        return hostGroup;
    }

    /** 把分号拼接的列值还原为标签列表，空值返回空列表。 */
    public List<String> getTags() {
        if (tags == null || tags.isBlank()) {
            return List.of();
        }
        return Arrays.stream(tags.split(TAG_SEPARATOR))
                .map(String::trim)
                .filter(tag -> !tag.isEmpty())
                .toList();
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    /** 用请求中的主机信息替换当前可变字段，时间戳由 JPA 生命周期回调维护。 */
    public void update(
            String hostname,
            String ipAddress,
            String operatingSystem,
            String status,
            String hostGroup,
            List<String> tags) {
        this.hostname = hostname;
        this.ipAddress = ipAddress;
        this.operatingSystem = operatingSystem;
        this.status = status;
        this.hostGroup = hostGroup;
        this.tags = serializeTags(tags);
    }

    /** 去空白、去重后按分号拼接；同时接受分号或逗号分隔的单个字符串。 */
    static String serializeTags(List<String> tags) {
        if (tags == null) {
            return null;
        }
        return tags.stream()
                .filter(tag -> tag != null)
                .flatMap(tag -> Arrays.stream(tag.split(TAG_SEPARATOR + "|,")))
                .map(String::trim)
                .filter(tag -> !tag.isEmpty())
                .distinct()
                .reduce((left, right) -> left + TAG_SEPARATOR + right)
                .orElse(null);
    }
}