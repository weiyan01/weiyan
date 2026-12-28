package com.agentstudy.hostdefense.active;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** 按主机 IP 查询外接设备管控记录。 */
public interface ExternalDeviceControlRepository extends JpaRepository<ExternalDeviceControl, UUID> {

    /** 返回指定主机 IP 的全部外接设备管控记录。 */
    List<ExternalDeviceControl> findByHostIp(String hostIp);
}