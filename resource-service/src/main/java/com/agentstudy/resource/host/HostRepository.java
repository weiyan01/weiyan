package com.agentstudy.resource.host;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** 提供主机实体的标准持久化操作和唯一主机名检查。 */
public interface HostRepository extends JpaRepository<Host, UUID> {

    /** 检查创建请求中的主机名是否已被占用。 */
    boolean existsByHostname(String hostname);

    /** 更新时检查重名记录，同时排除当前主机自身。 */
    boolean existsByHostnameAndIdNot(String hostname, UUID id);
}
