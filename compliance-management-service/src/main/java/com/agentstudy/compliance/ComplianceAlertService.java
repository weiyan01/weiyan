package com.agentstudy.compliance;

import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import com.agentstudy.common.elasticsearch.ElasticsearchDocumentStore;
import com.agentstudy.compliance.finding.ComplianceBaseline;
import com.agentstudy.compliance.finding.FileIntegrityRecord;
import com.agentstudy.compliance.finding.HighRiskPort;
import com.agentstudy.compliance.finding.HostFinding;
import com.agentstudy.compliance.finding.FindingStatus;
import com.agentstudy.compliance.finding.Malware;
import com.agentstudy.compliance.finding.Vulnerability;
import com.agentstudy.compliance.finding.WeakPassword;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** 将合规告警写入对应 PG 明细表及共享 ES 索引，不执行检测或处置。 */
@Service
public class ComplianceAlertService {

    private final ElasticsearchDocumentStore documentStore;
    private final String index;
    private final EntityManager entityManager;

    public ComplianceAlertService(
            ElasticsearchDocumentStore documentStore,
            @Value("${alerts.index:alerts}") String index,
            EntityManager entityManager) {
        this.documentStore = documentStore;
        this.index = index;
        this.entityManager = entityManager;
    }

    /** 先校验落库明细，再同步 ES；ES 写入失败时回滚 PG 事务。 */
    @Transactional
    public ComplianceAlertResponse create(ComplianceAlertRequest request) {
        Instant now = Instant.now();
        Instant detectedAt = request.detectedAt() == null ? now : request.detectedAt();
        HostFinding finding = createFinding(request, detectedAt);
        entityManager.persist(finding);
        entityManager.flush();
        return writeDocument(request, finding, detectedAt, now);
    }

    @Transactional
    public ComplianceAlertResponse observe(UUID key, ComplianceObservationRequest observation) {
        var request = observation.alert();
        Class<? extends HostFinding> entityType = switch (request.findingType()) {
            case VULNERABILITY -> Vulnerability.class;
            case WEAK_PASSWORD -> WeakPassword.class;
            case HIGH_RISK_PORT -> HighRiskPort.class;
            case MALWARE -> Malware.class;
            case FILE_INTEGRITY -> FileIntegrityRecord.class;
            case BASELINE -> ComplianceBaseline.class;
        };
        var matches = entityManager.createQuery(
                        "select f from " + entityType.getSimpleName() + " f where f.observationKey = :key",
                        entityType)
                .setParameter("key", key).setLockMode(LockModeType.PESSIMISTIC_WRITE).getResultList();
        Instant now = Instant.now();
        HostFinding finding;
        if (matches.isEmpty()) {
            if (observation.status() != FindingStatus.OPEN) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Observation does not exist");
            }
            finding = createFinding(request, request.detectedAt() == null ? now : request.detectedAt());
            finding.observe(key, observation.status(), request.severity(), now);
            entityManager.persist(finding);
        } else {
            finding = matches.getFirst();
            if (!finding.getHostIp().equals(request.hostIp())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Observation belongs to another host");
            }
            finding.observe(key, observation.status(), request.severity(), now);
        }
        entityManager.flush();
        if (!matches.isEmpty()) {
            Map<String, Object> changes = new LinkedHashMap<>();
            changes.put("status", finding.getStatus().name());
            changes.put("severity", finding.getSeverity().name());
            changes.put("updatedAt", now.toString());
            changes.put("lastSeenAt", now.toString());
            changes.put("details", request.details() == null ? Map.of() : request.details());
            try {
                documentStore.update(index, finding.getId().toString(), changes);
            } catch (IOException exception) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Unable to update observation in Elasticsearch", exception);
            }
            return new ComplianceAlertResponse(finding.getId().toString(), index);
        }
        return writeDocument(request, finding, finding.getDetectedAt(), now);
    }

    private ComplianceAlertResponse writeDocument(
            ComplianceAlertRequest request, HostFinding finding, Instant detectedAt, Instant now) {
        String id = finding.getId().toString();
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("category", "INTRUSION");
        document.put("type", request.type().name());
        document.put("severity", request.severity().name());
        document.put("status", finding.getStatus().name());
        document.put("title", request.title());
        document.put("description", request.description());
        document.put("hostname", request.hostname());
        document.put("hostIp", request.hostIp());
        document.put("findingType", request.findingType().name());
        document.put("finding", request.finding());
        document.put("sourceIp", request.sourceIp());
        document.put("destinationIp", request.destinationIp());
        document.put("details", request.details() == null ? Map.of() : request.details());
        document.put("detectedAt", detectedAt.toString());
        document.put("createdAt", finding.getCreatedAt().toString());
        document.put("updatedAt", now.toString());
        document.put("lastSeenAt", now.toString());
        // 所有告警写入统一索引，并使用 category/source 区分告警来源。
        document.put("source", "compliance-management-service");

        try {
            documentStore.index(index, id, document);
        } catch (IOException exception) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Unable to write alert to Elasticsearch", exception);
        }
        return new ComplianceAlertResponse(id, index);
    }

    private HostFinding createFinding(ComplianceAlertRequest request, Instant detectedAt) {
        var data = request.finding();
        String hostIp = request.hostIp();
        var severity = request.severity();
        String description = request.description();
        return switch (request.findingType()) {
            case VULNERABILITY -> new Vulnerability(hostIp, severity, detectedAt,
                    data.cveId(), request.title(), data.cvssScore(), data.affectedComponent(), description);
            case WEAK_PASSWORD -> new WeakPassword(hostIp, severity, detectedAt,
                    data.serviceName(), data.port(), data.accountName(), description);
            case HIGH_RISK_PORT -> new HighRiskPort(hostIp, severity, detectedAt,
                    data.port(), data.protocol(), data.serviceName(), description);
            case MALWARE -> new Malware(hostIp, severity, detectedAt,
                    data.malwareName(), data.malwareType(), data.filePath(), data.fileHash(), description);
            case FILE_INTEGRITY -> new FileIntegrityRecord(hostIp, severity, detectedAt,
                    data.filePath(), data.changeType(), data.expectedHash(), data.actualHash(), description);
            case BASELINE -> new ComplianceBaseline(hostIp, severity, detectedAt,
                    data.baselineName(), data.checkItem(), data.expectedValue(), data.actualValue(), description);
        };
    }
}
