package com.agentstudy.common.finding;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** 合规与主机防御共用的 OPEN 记录汇总规则，不依赖具体持久化框架。 */
public final class HostFindingQuery<T extends Enum<T> & HostFindingItem> {

    private final Class<T> itemType;
    private final String countsSql;

    public HostFindingQuery(Class<T> itemType) {
        this.itemType = itemType;
        // SQL 标识符只来自服务端枚举白名单。
        countsSql = Arrays.stream(itemType.getEnumConstants())
                .map(item -> "SELECT '" + item.name() + "' AS item, host_ip FROM "
                        + item.getTableName() + " WHERE status = 'OPEN'")
                .collect(Collectors.joining(" UNION ALL ",
                        "SELECT item, host_ip, COUNT(*) AS total FROM (",
                        ") findings GROUP BY item, host_ip ORDER BY host_ip, item"));
    }

    public String countsSql() {
        return countsSql;
    }

    public Overview<T> summarize(List<Count<T>> counts, List<Asset> assets, T selectedItem) {
        Map<T, Long> totals = new EnumMap<>(itemType);
        Map<String, Map<T, Long>> countsByIp = new LinkedHashMap<>();
        for (T item : itemType.getEnumConstants()) {
            totals.put(item, 0L);
        }
        counts.forEach(count -> {
            totals.merge(count.item(), count.total(), (left, right) -> left + right);
            countsByIp.computeIfAbsent(count.hostIp(), key -> new EnumMap<>(itemType))
                    .put(count.item(), count.total());
        });

        List<HostSummary> hosts = new ArrayList<>();
        var registeredIps = new HashSet<String>();
        assets.forEach(asset -> {
            registeredIps.add(asset.hostIp());
            List<String> tags = asset.tags() == null ? List.of() : Arrays.stream(asset.tags().split(";"))
                    .map(tag -> tag.trim()).filter(tag -> !tag.isEmpty()).toList();
            hosts.add(new HostSummary(asset.hostId(), asset.hostname(), asset.hostIp(),
                    asset.hostGroup(), tags, findingCount(countsByIp.get(asset.hostIp()), selectedItem)));
        });
        // 保留未登记 IP，避免全局统计包含记录却没有可查看的主机行。
        countsByIp.forEach((ip, itemCounts) -> {
            if (!registeredIps.contains(ip)) {
                hosts.add(new HostSummary(null, null, ip, null, List.of(), findingCount(itemCounts, selectedItem)));
            }
        });
        if (selectedItem != null) {
            hosts.removeIf(host -> host.findingCount() == 0);
        }
        hosts.sort(Comparator.comparing((HostSummary host) -> host.hostIp())
                .thenComparing(host -> host.hostname() == null ? "" : host.hostname()));
        List<ItemTotal<T>> items = Arrays.stream(itemType.getEnumConstants())
                .map(item -> new ItemTotal<>(item, item.getLabel(), item.getTableName(), totals.get(item)))
                .toList();
        return new Overview<>(items, List.copyOf(hosts), selectedItem);
    }

    private long findingCount(Map<T, Long> counts, T selectedItem) {
        if (counts == null) {
            return 0;
        }
        return selectedItem == null
                ? counts.values().stream().mapToLong(total -> total).sum()
                : counts.getOrDefault(selectedItem, 0L);
    }

    public record Count<T>(T item, String hostIp, long total) {
    }

    public record Asset(UUID hostId, String hostname, String hostIp, String hostGroup, String tags) {
    }

    public record HostSummary(
            UUID hostId, String hostname, String hostIp, String hostGroup, List<String> tags, long findingCount) {
    }

    public record ItemTotal<T>(T type, String label, String tableName, long total) {
    }

    public record Overview<T>(List<ItemTotal<T>> items, List<HostSummary> hosts, T selectedItem) {
    }
}
