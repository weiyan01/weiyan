package com.agentstudy.hostdefense.intrusion;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** 按主机 IP 查询非法 IP 登录记录。 */
public interface IllegalIpLoginRepository extends JpaRepository<IllegalIpLogin, UUID> {

    /** 返回指定主机 IP 的全部非法 IP 登录记录。 */
    List<IllegalIpLogin> findByHostIp(String hostIp);
}