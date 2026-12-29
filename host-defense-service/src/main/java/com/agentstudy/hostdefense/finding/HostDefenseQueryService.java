package com.agentstudy.hostdefense.finding;

import java.util.UUID;

import com.agentstudy.common.finding.HostFindingQuery;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 从 PostgreSQL 读取防御明细，复用合规页面的主机汇总规则。 */
@Service
public class HostDefenseQueryService {
    private static final HostFindingQuery<HostDefenseItem> QUERY = new HostFindingQuery<>(HostDefenseItem.class);

    private final JdbcTemplate jdbc;

    public HostDefenseQueryService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public HostFindingQuery.Overview<HostDefenseItem> overview(HostDefenseItem selectedItem) {
        var counts = jdbc.query(QUERY.countsSql(), (row, number) -> new HostFindingQuery.Count<>(
                HostDefenseItem.valueOf(row.getString("item")),
                row.getString("host_ip"),
                row.getLong("total")));
        var assets = jdbc.query(
                "SELECT id, hostname, ip_address, host_group, tags FROM hosts ORDER BY ip_address, hostname",
                (row, number) -> new HostFindingQuery.Asset(
                        row.getObject("id", UUID.class), row.getString("hostname"),
                        row.getString("ip_address"), row.getString("host_group"), row.getString("tags")));
        return QUERY.summarize(counts, assets, selectedItem);
    }
}
