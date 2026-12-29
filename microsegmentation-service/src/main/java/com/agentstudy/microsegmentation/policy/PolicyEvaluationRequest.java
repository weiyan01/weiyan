package com.agentstudy.microsegmentation.policy;

import java.time.Instant;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 策略判定请求：目的端口或服务名至少提供一个，同时提供时必须一致。 */
public record PolicyEvaluationRequest(
        @NotBlank @Size(max = 45) String sourceIp,
        @NotBlank @Size(max = 45) String destinationIp,
        @Min(1) @Max(65535) Integer destinationPort,
        @Size(max = 64) String service,
        Instant at) {
}