package com.agentstudy.compliance.finding;

import com.agentstudy.common.finding.HostFindingItem;

/** 只读查询允许访问的六类不合规明细表。 */
public enum ComplianceItem implements HostFindingItem {
    VULNERABILITY("漏洞", "vulnerabilities"),
    WEAK_PASSWORD("弱口令", "weak_passwords"),
    HIGH_RISK_PORT("高危端口", "high_risk_ports"),
    MALWARE("恶意代码", "malware_findings"),
    FILE_INTEGRITY("文件完整性", "file_integrity_findings"),
    BASELINE("合规基线", "compliance_baselines");

    private final String label;
    private final String tableName;

    ComplianceItem(String label, String tableName) {
        this.label = label;
        this.tableName = tableName;
    }

    public String getLabel() {
        return label;
    }

    public String getTableName() {
        return tableName;
    }
}
