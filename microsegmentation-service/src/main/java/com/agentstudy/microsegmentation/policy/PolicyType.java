package com.agentstudy.microsegmentation.policy;

/** 微隔离策略类型：黑名单优先拒绝，白名单允许通过。 */
public enum PolicyType {
    BLACKLIST,
    WHITELIST
}