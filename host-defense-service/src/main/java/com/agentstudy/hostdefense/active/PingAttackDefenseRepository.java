package com.agentstudy.hostdefense.active;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** 按主机 IP 查询 Ping 攻击防御记录。 */
public interface PingAttackDefenseRepository extends JpaRepository<PingAttackDefense, UUID> {

    /** 返回指定主机 IP 的全部 Ping 攻击防御记录。 */
    List<PingAttackDefense> findByHostIp(String hostIp);
}