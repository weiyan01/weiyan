package com.agentstudy.microsegmentation.policy;

import java.net.InetAddress;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import com.agentstudy.microsegmentation.flow.MicrosegmentationFlowRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 策略匹配组件：把源、目的、规则端口与生效时间段的判断集中在一处，
 * 供策略判定接口和告警写入流程共用，保证两条路径的匹配语义一致。
 */
@Component
public class PolicyMatcher {

    private static final Logger LOGGER = LoggerFactory.getLogger(PolicyMatcher.class);

    private static final Sort POLICY_ORDER = Sort.by(Sort.Order.asc("type"), Sort.Order.asc("name"));

    private final MicrosegmentationPolicyRepository policyRepository;

    private final MicrosegmentationFlowRepository flowRepository;

    private final JdbcTemplate jdbc;

    public PolicyMatcher(
            MicrosegmentationPolicyRepository policyRepository,
            MicrosegmentationFlowRepository flowRepository,
            JdbcTemplate jdbc) {
        this.policyRepository = policyRepository;
        this.flowRepository = flowRepository;
        this.jdbc = jdbc;
    }

    /**
     * 匹配一次访问；任一 IP 不是字面量地址时返回空，表示无法判定。
     * 始终解析两端的所属分组，便于调用方展示判定依据。
     */
    public Optional<PolicyMatch> match(String sourceIp, String destinationIp, int port, Instant at) {
        Optional<InetAddress> source = address(sourceIp);
        Optional<InetAddress> destination = address(destinationIp);
        if (source.isEmpty() || destination.isEmpty()) {
            return Optional.empty();
        }
        List<MicrosegmentationPolicy> candidates = enabledPolicies();
        String sourceGroup = hostGroup(sourceIp);
        String destinationGroup = hostGroup(destinationIp);
        List<MicrosegmentationPolicy> matched = candidates.stream()
                .filter(policy -> endpointMatches(
                        policy.getSourceType(), policy.getSourceValue(), source.get(), sourceGroup))
                .filter(policy -> endpointMatches(
                        policy.getDestinationType(), policy.getDestinationValue(), destination.get(), destinationGroup))
                .filter(policy -> ruleMatches(policy, port))
                .filter(policy -> timeWindowMatches(policy, at))
                .toList();
        return Optional.of(new PolicyMatch(sourceGroup, destinationGroup, matched));
    }

    /**
     * 判断一次访问是否应被现有启用策略阻断：
     * 黑名单命中直接阻断；白名单命中但时间窗内访问次数已达上限时同样阻断；
     * 未命中任何策略时返回空，流量保持 OPEN，只展示不标记。
     */
    public Optional<MicrosegmentationPolicy> denyMatch(
            String sourceIp, String destinationIp, Integer port, Instant at) {
        if (port == null) {
            return Optional.empty();
        }
        Optional<PolicyMatch> match = match(sourceIp, destinationIp, port, at);
        if (match.isEmpty()) {
            return Optional.empty();
        }
        Optional<MicrosegmentationPolicy> blacklist = match.get().blacklist();
        if (blacklist.isPresent()) {
            return blacklist;
        }
        for (MicrosegmentationPolicy policy : match.get().whitelists()) {
            if (policy.getFrequencyLimit() == null) {
                continue;
            }
            long accesses = countAccesses(
                    sourceIp, destinationIp, port, at, policy.getFrequencyWindowSeconds());
            if (accesses >= policy.getFrequencyLimit()) {
                return Optional.of(policy);
            }
        }
        return Optional.empty();
    }

    /** 统计同一来源、目的与端口在时间窗内已记录的访问次数。 */
    public long countAccesses(
            String sourceIp, String destinationIp, Integer port, Instant at, int windowSeconds) {
        return flowRepository.countBySourceIpAndDestinationIpAndDestinationPortAndDetectedAtBetween(
                sourceIp, destinationIp, port, at.minusSeconds(windowSeconds), at);
    }

    /** 解析 IP 字面量，非法地址返回空，由调用方决定是否报错或跳过。 */
    public Optional<InetAddress> address(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(InetAddress.ofLiteral(value.trim()));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    /** 从主机资源表解析 IP 所属分组；表或记录缺失时分组视为空。 */
    public String hostGroup(String ip) {
        try {
            List<String> groups = jdbc.queryForList(
                    "SELECT host_group FROM hosts WHERE ip_address = ? AND host_group IS NOT NULL "
                            + "ORDER BY hostname LIMIT 1",
                    String.class, ip);
            return groups.isEmpty() ? null : groups.getFirst();
        } catch (DataAccessException exception) {
            LOGGER.warn("Unable to resolve host group for {}: {}", ip, exception.getMessage());
            return null;
        }
    }

    private List<MicrosegmentationPolicy> enabledPolicies() {
        return policyRepository.findAll(POLICY_ORDER).stream()
                .filter(MicrosegmentationPolicy::isEnabled)
                .toList();
    }

    /** IP 端点按地址字面量比较，分组端点按 hosts.host_group 名称精确比较。 */
    private boolean endpointMatches(
            PolicyEndpointType type, String value, InetAddress address, String group) {
        if (type == PolicyEndpointType.IP) {
            // 存量策略可能带非法地址，解析失败时按不匹配处理，避免影响告警写入。
            return address(value).map(address::equals).orElse(false);
        }
        return group != null && value.trim().equals(group.trim());
    }

    private boolean ruleMatches(MicrosegmentationPolicy policy, int port) {
        Integer rulePort = policy.rulePort();
        return rulePort != null && rulePort == port;
    }

    /**
     * 时间段按服务器本地时区判断，起点包含、终点不包含；
     * 起点晚于终点表示跨零点，例如 22:00–06:00 覆盖当日夜间与次日凌晨。
     */
    private boolean timeWindowMatches(MicrosegmentationPolicy policy, Instant at) {
        LocalTime from = policy.getActiveFrom();
        if (from == null) {
            return true;
        }
        LocalTime to = policy.getActiveTo();
        LocalTime time = at.atZone(ZoneId.systemDefault()).toLocalTime();
        return from.isBefore(to)
                ? !time.isBefore(from) && time.isBefore(to)
                : !time.isBefore(from) || time.isBefore(to);
    }
}