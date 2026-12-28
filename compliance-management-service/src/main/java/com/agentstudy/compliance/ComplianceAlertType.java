package com.agentstudy.compliance;

/** 合规管理服务支持写入的告警类型。 */
public enum ComplianceAlertType {
    BRUTE_FORCE,
    PORT_SCAN,
    MALWARE,
    PRIVILEGE_ESCALATION,
    WEB_ATTACK,
    ABNORMAL_LOGIN,
    DATA_EXFILTRATION,
    OTHER
}
