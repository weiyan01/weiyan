package com.agentstudy.microsegmentation.flow;

/** 微隔离流量记录的处理状态。 */
public enum FlowStatus {
    OPEN,
    BLOCKED,
    ALLOWED,
    RESOLVED,
    IGNORED
}