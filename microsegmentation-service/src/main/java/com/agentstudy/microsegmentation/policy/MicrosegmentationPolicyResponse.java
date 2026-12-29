package com.agentstudy.microsegmentation.policy;

import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

/** 返回策略的完整字段；service 为 NetworkService 枚举名，port 与 service 只有一个非空。 */
public record MicrosegmentationPolicyResponse(
        UUID id,
        String name,
        PolicyType type,
        PolicyEndpointType sourceType,
        String sourceValue,
        PolicyEndpointType destinationType,
        String destinationValue,
        Integer port,
        String service,
        LocalTime activeFrom,
        LocalTime activeTo,
        Integer frequencyLimit,
        Integer frequencyWindowSeconds,
        boolean enabled,
        String description,
        Instant createdAt,
        Instant updatedAt) {

    public static MicrosegmentationPolicyResponse from(MicrosegmentationPolicy policy) {
        return new MicrosegmentationPolicyResponse(
                policy.getId(), policy.getName(), policy.getType(),
                policy.getSourceType(), policy.getSourceValue(),
                policy.getDestinationType(), policy.getDestinationValue(),
                policy.getPort(), policy.getServiceName(),
                policy.getActiveFrom(), policy.getActiveTo(),
                policy.getFrequencyLimit(), policy.getFrequencyWindowSeconds(),
                policy.isEnabled(), policy.getDescription(),
                policy.getCreatedAt(), policy.getUpdatedAt());
    }
}