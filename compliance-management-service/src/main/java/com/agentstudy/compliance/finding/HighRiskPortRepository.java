package com.agentstudy.compliance.finding;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** 按主机 IP 查询高危端口记录。 */
public interface HighRiskPortRepository extends JpaRepository<HighRiskPort, UUID> {

    /** 返回指定主机 IP 的全部高危端口记录。 */
    List<HighRiskPort> findByHostIp(String hostIp);
}