package com.agentstudy.resource.host;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** 对外返回主机信息及其由服务端维护的标识和时间戳。 */
public record HostResponse(
        UUID id,
        String hostname,
        String ipAddress,
        String operatingSystem,
        String status,
        String hostGroup,
        List<String> tags,
        Instant createdAt,
        Instant updatedAt) {

    /** 将持久化实体映射为不暴露实体行为的 API 响应。 */
    static HostResponse from(Host host) {
        return new HostResponse(
                host.getId(),
                host.getHostname(),
                host.getIpAddress(),
                host.getOperatingSystem(),
                host.getStatus(),
                host.getHostGroup(),
                host.getTags(),
                host.getCreatedAt(),
                host.getUpdatedAt());
    }
}