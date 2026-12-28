package com.agentstudy.hostdefense.active;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** 按主机 IP 查询应用白名单违规记录。 */
public interface ApplicationWhitelistViolationRepository extends JpaRepository<ApplicationWhitelistViolation, UUID> {

    /** 返回指定主机 IP 的全部应用白名单违规记录。 */
    List<ApplicationWhitelistViolation> findByHostIp(String hostIp);
}