package com.agentstudy.compliance.finding;

import java.util.UUID;

import com.agentstudy.common.finding.HostFindingQuery;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 按主机 IP 汇总真实 PostgreSQL 明细；不执行检测、修复或数据写入。 */
@Service
public class ComplianceQueryService {

    private static final HostFindingQuery<ComplianceItem> QUERY = new HostFindingQuery<>(ComplianceItem.class);

    private final JdbcTemplate jdbc;

    public ComplianceQueryService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 两次读取使用同一数据库快照，顶部总数不随主机筛选变化。 */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ComplianceOverview overview(ComplianceItem selectedItem) {
        var counts = jdbc.query(QUERY.countsSql(), (row, number) -> new HostFindingQuery.Count<>(
                ComplianceItem.valueOf(row.getString("item")),
                row.getString("host_ip"),
                row.getLong("total")));
        var assets = jdbc.query(
                "SELECT id, hostname, ip_address, host_group, tags FROM hosts ORDER BY ip_address, hostname",
                (row, number) -> new HostFindingQuery.Asset(
                        row.getObject("id", UUID.class),
                        row.getString("hostname"),
                        row.getString("ip_address"),
                        row.getString("host_group"),
                        row.getString("tags")));
        var result = QUERY.summarize(counts, assets, selectedItem);
        return new ComplianceOverview(
                result.items().stream().map(item -> new ComplianceOverview.ItemTotal(
                        item.type(), item.label(), item.tableName(), item.total())).toList(),
                result.hosts().stream().map(host -> new ComplianceOverview.HostSummary(
                        host.hostId(), host.hostname(), host.hostIp(), host.hostGroup(),
                        host.tags(), host.findingCount())).toList(),
                result.selectedItem());
    }
}
