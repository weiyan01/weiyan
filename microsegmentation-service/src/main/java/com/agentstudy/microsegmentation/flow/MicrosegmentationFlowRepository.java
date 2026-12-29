package com.agentstudy.microsegmentation.flow;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** 按主机 IP 查询微隔离流量记录，并提供策略频次统计所需的计数查询。 */
public interface MicrosegmentationFlowRepository extends JpaRepository<MicrosegmentationFlow, UUID> {

    /** 返回指定主机 IP 的全部微隔离流量记录。 */
    List<MicrosegmentationFlow> findByHostIp(String hostIp);

    /** 返回指定来源与目的 IP 之间的全部流量记录。 */
    List<MicrosegmentationFlow> findBySourceIpAndDestinationIp(String sourceIp, String destinationIp);

    /** 统计时间窗内同源、同目的、同端口的访问次数，用于策略的访问频次限制。 */
    long countBySourceIpAndDestinationIpAndDestinationPortAndDetectedAtBetween(
            String sourceIp, String destinationIp, Integer destinationPort, Instant from, Instant to);
}