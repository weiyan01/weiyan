package com.agentstudy.compliance.finding;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** 按主机 IP 查询文件完整性记录。 */
public interface FileIntegrityRecordRepository extends JpaRepository<FileIntegrityRecord, UUID> {

    /** 返回指定主机 IP 的全部文件完整性记录。 */
    List<FileIntegrityRecord> findByHostIp(String hostIp);
}