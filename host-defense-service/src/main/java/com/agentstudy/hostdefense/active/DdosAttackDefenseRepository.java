package com.agentstudy.hostdefense.active;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** 按主机 IP 查询 DDoS 攻击防御记录。 */
public interface DdosAttackDefenseRepository extends JpaRepository<DdosAttackDefense, UUID> {

    /** 返回指定主机 IP 的全部 DDoS 攻击防御记录。 */
    List<DdosAttackDefense> findByHostIp(String hostIp);
}