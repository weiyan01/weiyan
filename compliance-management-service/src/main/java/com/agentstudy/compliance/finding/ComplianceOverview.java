package com.agentstudy.compliance.finding;

import java.util.List;
import java.util.UUID;

/** 全局合规项计数与当前选择项对应的主机视图。 */
public record ComplianceOverview(
        List<ItemTotal> items,
        List<HostSummary> hosts,
        ComplianceItem selectedItem) {

    public record ItemTotal(ComplianceItem type, String label, String tableName, long total) {
    }

    public record HostSummary(
            UUID hostId,
            String hostname,
            String hostIp,
            String hostGroup,
            List<String> tags,
            long findingCount) {
    }
}
