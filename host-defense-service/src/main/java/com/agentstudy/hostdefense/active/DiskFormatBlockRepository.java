package com.agentstudy.hostdefense.active;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** 按主机 IP 查询磁盘格式化拦截记录。 */
public interface DiskFormatBlockRepository extends JpaRepository<DiskFormatBlock, UUID> {

    /** 返回指定主机 IP 的全部磁盘格式化拦截记录。 */
    List<DiskFormatBlock> findByHostIp(String hostIp);
}