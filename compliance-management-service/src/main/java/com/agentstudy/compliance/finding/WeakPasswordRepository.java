package com.agentstudy.compliance.finding;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** 按主机 IP 查询弱口令记录。 */
public interface WeakPasswordRepository extends JpaRepository<WeakPassword, UUID> {

    /** 返回指定主机 IP 的全部弱口令记录。 */
    List<WeakPassword> findByHostIp(String hostIp);
}