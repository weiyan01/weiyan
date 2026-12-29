package com.agentstudy.hostdefense;

import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import com.agentstudy.common.elasticsearch.ElasticsearchDocumentStore;
import com.agentstudy.hostdefense.active.ApplicationWhitelistViolation;
import com.agentstudy.hostdefense.active.BufferOverflowDefense;
import com.agentstudy.hostdefense.active.DdosAttackDefense;
import com.agentstudy.hostdefense.active.DiskFormatBlock;
import com.agentstudy.hostdefense.active.ExternalDeviceControl;
import com.agentstudy.hostdefense.active.PingAttackDefense;
import com.agentstudy.hostdefense.active.ProcessProtectionEvent;
import com.agentstudy.hostdefense.intrusion.BruteForceAttack;
import com.agentstudy.hostdefense.intrusion.IllegalAccountLogin;
import com.agentstudy.hostdefense.intrusion.IllegalIpLogin;
import com.agentstudy.hostdefense.intrusion.ReverseShellDetection;
import com.agentstudy.hostdefense.intrusion.RootkitDetection;
import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** 将主机防御告警写入对应 PG 明细表及共享 ES 索引，不执行防御操作。 */
@Service
public class HostDefenseAlertService {

    private final ElasticsearchDocumentStore documentStore;
    private final String index;
    private final EntityManager entityManager;

    public HostDefenseAlertService(
            ElasticsearchDocumentStore documentStore,
            @Value("${alerts.index:alerts}") String index,
            EntityManager entityManager) {
        this.documentStore = documentStore;
        this.index = index;
        this.entityManager = entityManager;
    }

    /** PG 明细与 ES 共用 ID；ES 写入失败时回滚 PG 事务。 */
    @Transactional
    public HostDefenseAlertResponse create(HostDefenseAlertRequest request) {
        Instant now = Instant.now();
        Instant detectedAt = request.discoveredAt() == null ? now : request.discoveredAt();
        Object finding = createFinding(request, detectedAt);
        entityManager.persist(finding);
        entityManager.flush();
        Object identifier = entityManager.getEntityManagerFactory().getPersistenceUnitUtil().getIdentifier(finding);
        if (!(identifier instanceof UUID findingId)) {
            throw new IllegalStateException("Persisted host defense finding has no UUID identifier");
        }
        String id = findingId.toString();
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("category", "VULNERABILITY");
        document.put("type", request.type().name());
        document.put("severity", request.severity().name());
        document.put("status", "OPEN");
        document.put("title", request.title());
        document.put("description", request.description());
        document.put("cveId", request.cveId());
        document.put("cvssScore", request.cvssScore());
        document.put("hostname", request.hostname());
        document.put("hostIp", request.hostIp());
        document.put("findingType", request.findingType().name());
        document.put("finding", request.finding());
        document.put("affectedComponent", request.affectedComponent());
        document.put("fixSuggestion", request.fixSuggestion());
        document.put("details", request.details() == null ? Map.of() : request.details());
        document.put("detectedAt", detectedAt.toString());
        document.put("createdAt", now.toString());
        // category/source 让告警查询服务可在同一索引中区分主机防御告警。
        document.put("source", "host-defense-service");

        try {
            documentStore.index(index, id, document);
        } catch (IOException exception) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Unable to write alert to Elasticsearch", exception);
        }
        return new HostDefenseAlertResponse(id, index);
    }

    private Object createFinding(HostDefenseAlertRequest request, Instant detectedAt) {
        var data = request.finding();
        String hostIp = request.hostIp();
        var severity = request.severity();
        String description = request.description();
        return switch (request.findingType()) {
            case BRUTE_FORCE -> new BruteForceAttack(hostIp, severity, detectedAt,
                    data.sourceIp(), data.serviceName(), data.servicePort(), data.accountName(), data.attemptCount(), description);
            case ILLEGAL_IP_LOGIN -> new IllegalIpLogin(hostIp, severity, detectedAt,
                    data.sourceIp(), data.accountName(), data.authType(), data.ipLocation(), description);
            case ILLEGAL_ACCOUNT_LOGIN -> new IllegalAccountLogin(hostIp, severity, detectedAt,
                    data.accountName(), data.sourceIp(), data.authType(), data.accountReason(), description);
            case REVERSE_SHELL -> new ReverseShellDetection(hostIp, severity, detectedAt,
                    data.processName(), data.processId(), data.parentProcess(), data.remoteIp(),
                    data.remotePort(), data.commandLine(), description);
            case ROOTKIT -> new RootkitDetection(hostIp, severity, detectedAt,
                    data.rootkitName(), data.rootkitType(), data.filePath(), data.kernelModule(), description);
            case DDOS -> new DdosAttackDefense(hostIp, severity, detectedAt,
                    data.sourceIp(), data.attackType(), data.protocol(), data.targetPort(),
                    data.packetsPerSecond(), data.bandwidthMbps(), description);
            case APPLICATION_WHITELIST -> new ApplicationWhitelistViolation(hostIp, severity, detectedAt,
                    data.processName(), data.filePath(), data.fileHash(), data.publisher(), data.action(), description);
            case EXTERNAL_DEVICE -> new ExternalDeviceControl(hostIp, severity, detectedAt,
                    data.deviceType(), data.deviceName(), data.deviceId(), data.mountPoint(), data.accountName(), data.action(), description);
            case PING_ATTACK -> new PingAttackDefense(hostIp, severity, detectedAt,
                    data.sourceIp(), data.icmpType(), data.packetSize(), data.packetCount(),
                    data.thresholdPerSecond(), data.action(), description);
            case BUFFER_OVERFLOW -> new BufferOverflowDefense(hostIp, severity, detectedAt,
                    data.processName(), data.processId(), data.targetModule(), data.overflowTechnique(), description);
            case DISK_FORMAT -> new DiskFormatBlock(hostIp, severity, detectedAt,
                    data.devicePath(), data.commandLine(), data.processName(), data.accountName(), description);
            case PROCESS_PROTECTION -> new ProcessProtectionEvent(hostIp, severity, detectedAt,
                    data.protectedProcess(), data.protectedProcessId(), data.operation(),
                    data.processName(), data.processId(), description);
        };
    }
}
