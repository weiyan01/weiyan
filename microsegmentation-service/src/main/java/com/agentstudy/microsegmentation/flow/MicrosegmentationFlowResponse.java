package com.agentstudy.microsegmentation.flow;

import java.time.Instant;
import java.util.UUID;

import com.agentstudy.microsegmentation.MicrosegmentationAlertSeverity;
import com.agentstudy.microsegmentation.MicrosegmentationAlertType;

/** 原样返回数据库流量字段，trafficType 仅用于图形分区，不覆盖 direction。 */
public record MicrosegmentationFlowResponse(
        UUID id,
        String hostIp,
        String sourceIp,
        String destinationIp,
        Integer sourcePort,
        Integer destinationPort,
        String protocol,
        String direction,
        MicrosegmentationAlertType eventType,
        MicrosegmentationAlertSeverity severity,
        FlowStatus status,
        String policyName,
        String action,
        String description,
        Instant detectedAt,
        Instant createdAt,
        Instant updatedAt,
        FlowTrafficType trafficType) {

    public static MicrosegmentationFlowResponse from(MicrosegmentationFlow flow, FlowTrafficType trafficType) {
        return new MicrosegmentationFlowResponse(
                flow.getId(), flow.getHostIp(), flow.getSourceIp(), flow.getDestinationIp(),
                flow.getSourcePort(), flow.getDestinationPort(), flow.getProtocol(), flow.getDirection(),
                flow.getEventType(), flow.getSeverity(), flow.getStatus(), flow.getPolicyName(), flow.getAction(),
                flow.getDescription(), flow.getDetectedAt(), flow.getCreatedAt(), flow.getUpdatedAt(), trafficType);
    }
}
