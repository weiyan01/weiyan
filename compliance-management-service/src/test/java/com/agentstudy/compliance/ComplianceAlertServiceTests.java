package com.agentstudy.compliance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;

import com.agentstudy.common.elasticsearch.ElasticsearchDocumentStore;
import com.agentstudy.compliance.finding.ComplianceItem;
import com.agentstudy.compliance.finding.FindingStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@DataJpaTest
@Import(ComplianceAlertService.class)
@TestPropertySource(properties = {"alerts.index=alerts-test", "spring.jpa.hibernate.ddl-auto=create-drop"})
class ComplianceAlertServiceTests {

    private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules();

    @MockitoBean
    private ElasticsearchDocumentStore documentStore;

    @Autowired
    private ComplianceAlertService service;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @SuppressWarnings("unchecked")
    void writesComplianceAlertToConfiguredIndex() throws Exception {
        var request = request(ComplianceItem.VULNERABILITY);
        ComplianceAlertResponse response = service.create(request);

        ArgumentCaptor<Map<String, Object>> document = ArgumentCaptor.forClass(Map.class);
        verify(documentStore).index(eq("alerts-test"), eq(response.id()), document.capture());
        assertThat(response.index()).isEqualTo("alerts-test");
        assertThat(document.getValue())
                .containsEntry("category", "INTRUSION")
                .containsEntry("type", "BRUTE_FORCE")
                .containsEntry("severity", "HIGH")
                .containsEntry("status", "OPEN")
                .containsEntry("detectedAt", "2026-12-23T12:00:00Z")
                .containsEntry("hostIp", request.hostIp())
                .containsEntry("findingType", "VULNERABILITY")
                .containsEntry("finding", request.finding())
                .containsEntry("details", Map.of("attempts", 20));
    }

    @ParameterizedTest
    @EnumSource(ComplianceItem.class)
    void persistsEachCategoryWithTheSameIdAndOriginalFields(ComplianceItem item) throws Exception {
        var request = request(item);
        var response = service.create(request);
        var row = jdbc.queryForMap("SELECT * FROM " + item.getTableName() + " WHERE id = ?",
                UUID.fromString(response.id()));
        assertThat(row).containsEntry("host_ip", request.hostIp())
                .containsEntry("severity", "HIGH").containsEntry("status", "OPEN");
        String column = switch (item) {
            case VULNERABILITY -> "affected_component";
            case WEAK_PASSWORD -> "account_name";
            case HIGH_RISK_PORT -> "service_name";
            case MALWARE -> "file_path";
            case FILE_INTEGRITY -> "actual_hash";
            case BASELINE -> "actual_value";
        };
        String expected = switch (item) {
            case VULNERABILITY -> "openssh";
            case WEAK_PASSWORD -> "selftest-account";
            case HIGH_RISK_PORT -> "redis";
            case MALWARE -> "/tmp/selftest.bin";
            case FILE_INTEGRITY -> "actual";
            case BASELINE -> "yes";
        };
        assertThat(row.get(column)).isEqualTo(expected);
        verify(documentStore).index(eq("alerts-test"), eq(response.id()), any());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void rollsBackPostgresWhenElasticsearchFails() throws Exception {
        doThrow(new IOException("unavailable")).when(documentStore).index(anyString(), anyString(), any());
        assertThatThrownBy(() -> service.create(request(ComplianceItem.VULNERABILITY)))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM vulnerabilities", Long.class)).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            ",\"findingType\":\"NOT_A_TABLE\",\"hostIp\":\"10.20.10.11\",\"finding\":{}",
            ",\"findingType\":\"BASELINE\",\"hostIp\":\"10.20.10.11\",\"finding\":{}",
            ",\"findingType\":\"HIGH_RISK_PORT\",\"hostIp\":\"10.20.10.11\",\"finding\":{\"port\":70000,\"protocol\":\"TCP\"}",
            ",\"findingType\":\"VULNERABILITY\",\"hostIp\":\"\",\"finding\":{}"
    })
    void rejectsIncompleteOrInvalidDetailsBeforeWriting(String fields) throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new ComplianceAlertController(service)).build();
        mvc.perform(post("/intrusion-alerts").contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"OTHER\",\"severity\":\"HIGH\",\"title\":\"selftest\"" + fields + "}"))
                .andExpect(status().isBadRequest());
        org.mockito.Mockito.verifyNoInteractions(documentStore);
    }

    @ParameterizedTest
    @EnumSource(ComplianceItem.class)
    void observationsRefreshResolveAndReopenWithoutDuplicatingRows(ComplianceItem item) throws Exception {
        UUID key = UUID.randomUUID();
        var alert = request(item);
        var first = service.observe(key, new ComplianceObservationRequest(alert, FindingStatus.OPEN));
        var createdAt = jdbc.queryForMap("SELECT * FROM " + item.getTableName()
                + " WHERE id = ?", UUID.fromString(first.id())).get("created_at");
        for (var state : new FindingStatus[] {FindingStatus.OPEN, FindingStatus.RESOLVED, FindingStatus.OPEN}) {
            assertThat(service.observe(key, new ComplianceObservationRequest(alert, state)).id())
                    .isEqualTo(first.id());
            assertThat(jdbc.queryForMap("SELECT * FROM " + item.getTableName() + " WHERE observation_key = ?", key))
                    .containsEntry("status", state.name()).containsEntry("created_at", createdAt);
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM " + item.getTableName()
                + " WHERE observation_key = ?", Long.class, key)).isEqualTo(1);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> documents = ArgumentCaptor.forClass(Map.class);
        verify(documentStore).index(eq("alerts-test"), eq(first.id()), any());
        verify(documentStore, org.mockito.Mockito.times(3))
                .update(eq("alerts-test"), eq(first.id()), documents.capture());
        assertThat(documents.getAllValues().get(1)).containsEntry("status", "RESOLVED");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void failedObservationUpdateRollsBackStatusAndCanBeRepeatedSafely() throws Exception {
        UUID key = UUID.randomUUID();
        var alert = request(ComplianceItem.BASELINE);
        var first = service.observe(key, new ComplianceObservationRequest(alert, FindingStatus.OPEN));
        doThrow(new IOException("unavailable")).when(documentStore).update(anyString(), anyString(), any());
        assertThatThrownBy(() -> service.observe(key,
                new ComplianceObservationRequest(alert, FindingStatus.RESOLVED)))
                .isInstanceOf(ResponseStatusException.class);
        assertThat(jdbc.queryForMap("SELECT * FROM compliance_baselines WHERE observation_key = ?", key))
                .containsEntry("status", "OPEN").containsEntry("id", UUID.fromString(first.id()));
    }

    @Test
    void observationRejectsMissingStatusAndUnknownRecovery() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new ComplianceAlertController(service)).build();
        mvc.perform(put("/intrusion-alerts/observations/" + UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON).content("{\"alert\":"
                        + JSON.writeValueAsString(request(ComplianceItem.BASELINE)) + "}"))
                .andExpect(status().isBadRequest());
        assertThatThrownBy(() -> service.observe(UUID.randomUUID(),
                new ComplianceObservationRequest(request(ComplianceItem.BASELINE), FindingStatus.RESOLVED)))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        org.mockito.Mockito.verifyNoInteractions(documentStore);
    }

    private ComplianceAlertRequest request(ComplianceItem item) throws Exception {
        String finding = switch (item) {
            case VULNERABILITY -> "{\"cveId\":\"CVE-2024-6387\",\"cvssScore\":8.1,\"affectedComponent\":\"openssh\"}";
            case WEAK_PASSWORD -> "{\"serviceName\":\"SSH\",\"port\":22,\"accountName\":\"selftest-account\"}";
            case HIGH_RISK_PORT -> "{\"port\":6379,\"protocol\":\"TCP\",\"serviceName\":\"redis\"}";
            case MALWARE -> "{\"malwareName\":\"selftest\",\"malwareType\":\"TEST\",\"filePath\":\"/tmp/selftest.bin\"}";
            case FILE_INTEGRITY -> "{\"filePath\":\"/etc/ssh/sshd_config\",\"changeType\":\"MODIFIED\",\"expectedHash\":\"expected\",\"actualHash\":\"actual\"}";
            case BASELINE -> "{\"baselineName\":\"Campus baseline\",\"checkItem\":\"PermitRootLogin\",\"expectedValue\":\"no\",\"actualValue\":\"yes\"}";
        };
        return JSON.readValue("""
                {"type":"BRUTE_FORCE","severity":"HIGH","title":"SSH brute force","description":"Self-test",
                 "hostname":"worker-01","sourceIp":"198.51.100.8","destinationIp":"192.0.2.10",
                 "detectedAt":"2026-12-23T12:00:00Z","details":{"attempts":20},
                 "hostIp":"10.20.10.11","findingType":"%s","finding":%s}
                """.formatted(item.name(), finding), ComplianceAlertRequest.class);
    }
}
