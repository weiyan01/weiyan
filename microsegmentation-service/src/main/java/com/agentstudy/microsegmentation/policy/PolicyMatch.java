package com.agentstudy.microsegmentation.policy;

import java.util.List;
import java.util.Optional;

/** 一次端点解析与策略匹配的结果：包含解析出的主机分组和全部命中的启用策略。 */
public record PolicyMatch(
        String sourceGroup,
        String destinationGroup,
        List<MicrosegmentationPolicy> policies) {

    /** 命中的黑名单策略，按类型与名称排序后的第一条。 */
    public Optional<MicrosegmentationPolicy> blacklist() {
        return policies.stream().filter(policy -> policy.getType() == PolicyType.BLACKLIST).findFirst();
    }

    /** 命中的白名单策略，保持类型与名称排序。 */
    public List<MicrosegmentationPolicy> whitelists() {
        return policies.stream().filter(policy -> policy.getType() == PolicyType.WHITELIST).toList();
    }
}