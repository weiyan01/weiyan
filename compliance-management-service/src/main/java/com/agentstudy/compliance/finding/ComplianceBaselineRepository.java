package com.agentstudy.compliance.finding;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** 按主机 IP 查询合规基线不合规记录。 */
public interface ComplianceBaselineRepository extends JpaRepository<ComplianceBaseline, UUID> {

    /** 返回指定主机 IP 的全部不合规基线记录。 */
    List<ComplianceBaseline> findByHostIp(String hostIp);
}