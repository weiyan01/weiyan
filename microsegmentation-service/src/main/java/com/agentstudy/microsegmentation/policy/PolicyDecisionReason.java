package com.agentstudy.microsegmentation.policy;

/** 判定结果的原因，便于前端解释命中依据。 */
public enum PolicyDecisionReason {
    BLACKLIST_MATCH,
    WHITELIST_MATCH,
    FREQUENCY_EXCEEDED,
    NO_MATCH
}