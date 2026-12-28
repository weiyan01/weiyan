package com.agentstudy.microsegmentation;

/** 外部系统可提交的微隔离事件类型；枚举仅用于分类，不触发处置。 */
public enum MicrosegmentationAlertType {
    POLICY_VIOLATION,
    UNAUTHORIZED_CONNECTION,
    LATERAL_MOVEMENT,
    TRAFFIC_BLOCKED,
    POLICY_MISMATCH,
    OTHER
}
