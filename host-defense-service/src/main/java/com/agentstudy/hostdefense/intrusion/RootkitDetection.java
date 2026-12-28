package com.agentstudy.hostdefense.intrusion;

import java.time.Instant;

import com.agentstudy.hostdefense.HostDefenseAlertSeverity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** 主机上检测到的 rootkit。 */
@Entity
@Table(name = "rootkit_detections", indexes = @Index(name = "idx_rootkit_detections_host_ip", columnList = "host_ip"))
public class RootkitDetection extends HostIntrusion {

    @Column(name = "rootkit_name", nullable = false, length = 255)
    private String rootkitName;

    @Column(name = "rootkit_type", nullable = false, length = 64)
    private String rootkitType;

    @Column(name = "file_path", length = 512)
    private String filePath;

    @Column(name = "kernel_module", length = 255)
    private String kernelModule;

    @Column(name = "description", length = 4000)
    private String description;

    protected RootkitDetection() {
    }

    public RootkitDetection(
            String hostIp,
            HostDefenseAlertSeverity severity,
            Instant detectedAt,
            String rootkitName,
            String rootkitType,
            String filePath,
            String kernelModule,
            String description) {
        super(hostIp, severity, detectedAt);
        this.rootkitName = rootkitName;
        this.rootkitType = rootkitType;
        this.filePath = filePath;
        this.kernelModule = kernelModule;
        this.description = description;
    }

    public String getRootkitName() {
        return rootkitName;
    }

    public String getRootkitType() {
        return rootkitType;
    }

    public String getFilePath() {
        return filePath;
    }

    public String getKernelModule() {
        return kernelModule;
    }

    public String getDescription() {
        return description;
    }
}