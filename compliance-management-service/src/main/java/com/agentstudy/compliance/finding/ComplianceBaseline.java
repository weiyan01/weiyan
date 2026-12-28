package com.agentstudy.compliance.finding;

import java.time.Instant;

import com.agentstudy.compliance.ComplianceAlertSeverity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** 主机未通过的合规基线检查项。 */
@Entity
@Table(name = "compliance_baselines", indexes = @Index(name = "idx_compliance_baselines_host_ip", columnList = "host_ip"))
public class ComplianceBaseline extends HostFinding {

    @Column(name = "baseline_name", nullable = false, length = 255)
    private String baselineName;

    @Column(name = "check_item", nullable = false, length = 255)
    private String checkItem;

    @Column(name = "expected_value", nullable = false, length = 512)
    private String expectedValue;

    @Column(name = "actual_value", length = 512)
    private String actualValue;

    @Column(name = "description", length = 4000)
    private String description;

    protected ComplianceBaseline() {
    }

    public ComplianceBaseline(
            String hostIp,
            ComplianceAlertSeverity severity,
            Instant detectedAt,
            String baselineName,
            String checkItem,
            String expectedValue,
            String actualValue,
            String description) {
        super(hostIp, severity, detectedAt);
        this.baselineName = baselineName;
        this.checkItem = checkItem;
        this.expectedValue = expectedValue;
        this.actualValue = actualValue;
        this.description = description;
    }

    public String getBaselineName() {
        return baselineName;
    }

    public String getCheckItem() {
        return checkItem;
    }

    public String getExpectedValue() {
        return expectedValue;
    }

    public String getActualValue() {
        return actualValue;
    }

    public String getDescription() {
        return description;
    }
}