package com.agentstudy.hostdefense.active;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** 按主机 IP 查询进程保护记录。 */
public interface ProcessProtectionEventRepository extends JpaRepository<ProcessProtectionEvent, UUID> {

    /** 返回指定主机 IP 的全部进程保护记录。 */
    List<ProcessProtectionEvent> findByHostIp(String hostIp);
}