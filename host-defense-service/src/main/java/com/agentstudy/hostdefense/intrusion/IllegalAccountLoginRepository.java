package com.agentstudy.hostdefense.intrusion;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** 按主机 IP 查询非法帐户登录记录。 */
public interface IllegalAccountLoginRepository extends JpaRepository<IllegalAccountLogin, UUID> {

    /** 返回指定主机 IP 的全部非法帐户登录记录。 */
    List<IllegalAccountLogin> findByHostIp(String hostIp);
}