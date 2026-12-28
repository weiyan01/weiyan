package com.agentstudy.hostdefense.intrusion;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** 按主机 IP 查询 rootkit 检测记录。 */
public interface RootkitDetectionRepository extends JpaRepository<RootkitDetection, UUID> {

    /** 返回指定主机 IP 的全部 rootkit 检测记录。 */
    List<RootkitDetection> findByHostIp(String hostIp);
}