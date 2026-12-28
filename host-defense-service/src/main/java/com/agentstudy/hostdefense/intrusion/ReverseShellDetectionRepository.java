package com.agentstudy.hostdefense.intrusion;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** 按主机 IP 查询反弹 shell 检测记录。 */
public interface ReverseShellDetectionRepository extends JpaRepository<ReverseShellDetection, UUID> {

    /** 返回指定主机 IP 的全部反弹 shell 检测记录。 */
    List<ReverseShellDetection> findByHostIp(String hostIp);
}