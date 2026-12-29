package com.agentstudy.microsegmentation.policy;

import jakarta.validation.constraints.NotNull;

/** 启用/停用策略的请求体：启用时参与流量标记，停用时只展示策略定义。 */
public record MicrosegmentationPolicyEnabledRequest(@NotNull Boolean enabled) {
}