package com.agentstudy.microsegmentation.policy;

import java.time.LocalTime;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 创建与更新策略的请求；端口与服务名互斥，时间段与频次字段需成对出现。 */
public record MicrosegmentationPolicyRequest(
        @NotBlank @Size(max = 100) String name,
        @NotNull PolicyType type,
        @NotNull PolicyEndpointType sourceType,
        @NotBlank @Size(max = 100) String sourceValue,
        @NotNull PolicyEndpointType destinationType,
        @NotBlank @Size(max = 100) String destinationValue,
        @Min(1) @Max(65535) Integer port,
        @Size(max = 64) String service,
        LocalTime activeFrom,
        LocalTime activeTo,
        @Min(1) @Max(100000) Integer frequencyLimit,
        @Min(1) @Max(86400) Integer frequencyWindowSeconds,
        Boolean enabled,
        @Size(max = 1000) String description) {
}