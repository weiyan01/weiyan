package com.agentstudy.hostdefense.intrusion;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** 按主机 IP 查询暴力破解记录。 */
public interface BruteForceAttackRepository extends JpaRepository<BruteForceAttack, UUID> {

    /** 返回指定主机 IP 的全部暴力破解记录。 */
    List<BruteForceAttack> findByHostIp(String hostIp);
}