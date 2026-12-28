package com.agentstudy.hostdefense.active;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** 按主机 IP 查询缓冲区溢出防御记录。 */
public interface BufferOverflowDefenseRepository extends JpaRepository<BufferOverflowDefense, UUID> {

    /** 返回指定主机 IP 的全部缓冲区溢出防御记录。 */
    List<BufferOverflowDefense> findByHostIp(String hostIp);
}