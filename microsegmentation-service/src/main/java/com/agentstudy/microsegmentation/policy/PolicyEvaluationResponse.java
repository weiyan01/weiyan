package com.agentstudy.microsegmentation.policy;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** 策略判定结果；默认拒绝，黑名单优先于白名单，频次超限时白名单也会拒绝。 */
public record PolicyEvaluationResponse(
        PolicyDecision decision,
        PolicyDecisionReason reason,
        Integer effectivePort,
        String sourceGroup,
        String destinationGroup,
        Integer observedAccesses,
        Instant evaluatedAt,
        List<MatchedPolicy> matchedPolicies) {

    /** 命中的策略摘要，便于审计判定依据。 */
    public record MatchedPolicy(UUID id, String name, PolicyType type, Integer port, String service) {
    }
}