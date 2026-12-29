package com.agentstudy.resource.host;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 主机创建和更新请求；字段长度及非空要求由 Bean Validation 校验。 */
public record HostRequest(
        @NotBlank @Size(max = 255) String hostname,
        @NotBlank @Size(max = 45) String ipAddress,
        @NotBlank @Size(max = 100) String operatingSystem,
        @NotBlank @Size(max = 32) String status,
        @Size(max = 100) String hostGroup,
        // 兼容标签数组与 "web;prod" 这类单个分号字符串两种写法。
        @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
        @Size(max = 20) List<@NotBlank @Size(max = 50) String> tags) {
}