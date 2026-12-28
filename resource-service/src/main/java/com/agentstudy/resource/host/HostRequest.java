package com.agentstudy.resource.host;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 主机创建和更新请求；字段长度及非空要求由 Bean Validation 校验。 */
public record HostRequest(
        @NotBlank @Size(max = 255) String hostname,
        @NotBlank @Size(max = 45) String ipAddress,
        @NotBlank @Size(max = 100) String operatingSystem,
        @NotBlank @Size(max = 32) String status) {
}
