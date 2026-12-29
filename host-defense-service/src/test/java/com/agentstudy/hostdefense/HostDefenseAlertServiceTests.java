package com.agentstudy.hostdefense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;

import com.agentstudy.common.elasticsearch.ElasticsearchDocumentStore;
import com.agentstudy.hostdefense.finding.HostDefenseItem;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@DataJpaTest
@Import(HostDefenseAlertService.class)
@TestPropertySource(properties = {"alerts.index=alerts-test", "spring.jpa.hibernate.ddl-auto=create-drop"})
class HostDefenseAlertServiceTests {

    private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules();

    @MockitoBean
    private ElasticsearchDocumentStore documentStore;

    @Autowired
    private HostDefenseAlertService service;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @SuppressWarnings("unchecked")
    void writesHostDefenseAlertToConfiguredIndex() throws Exception {
        var request = request(HostDefenseItem.BUFFER_OVERFLOW);
        HostDefenseAlertResponse response = service.create(request);

        ArgumentCaptor<Map<String, Object>> document = ArgumentCaptor.forClass(Map.class);
        verify(documentStore).index(eq("alerts-test"), eq(response.id()), document.capture());
        assertThat(response.index()).isEqualTo("alerts-test");
        assertThat(document.getValue())
                .containsEntry("category", "VULNERABILITY")
                .containsEntry("type", "SOFTWARE")
                .containsEntry("severity", "CRITICAL")
                .containsEntry("cveId", "CVE-2024-6387")
                .containsEntry("cvssScore", 8.1)
                .containsEntry("detectedAt", "2026-12-24T01:00:00Z")
                .containsEntry("hostIp", request.hostIp())
                .containsEntry("findingType", "BUFFER_OVERFLOW")
                .containsEntry("finding", request.finding())
                .containsEntry("details", Map.of());
    }

    @ParameterizedTest
    @EnumSource(HostDefenseItem.class)
    void persistsEveryDefenseCategoryWithTheSameId(HostDefenseItem item) throws Exception {
        var request = request(item);
        var response = service.create(request);
        var row = jdbc.queryForMap("SELECT * FROM " + item.getTableName() + " WHERE id = ?",
                UUID.fromString(response.id()));
        assertThat(row).containsEntry("host_ip", request.hostIp())
                .containsEntry("severity", "CRITICAL").containsEntry("status", "OPEN")
                .containsEntry("description", "Self-test");
        verify(documentStore).index(eq("alerts-test"), eq(response.id()), any());
        if (item == HostDefenseItem.BRUTE_FORCE) {
            assertThat(row).containsEntry("attempt_count", 12).containsEntry("service_port", 22);
        } else if (item == HostDefenseItem.DDOS) {
            assertThat(row).containsEntry("packets_per_second", 100L).containsEntry("bandwidth_mbps", 1.5);
        } else if (item == HostDefenseItem.PROCESS_PROTECTION) {
            assertThat(row).containsEntry("protected_process_id", 100).containsEntry("operation", "TERMINATE_ATTEMPT");
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void rollsBackPostgresWhenElasticsearchFails() throws Exception {
        doThrow(new IOException("unavailable")).when(documentStore).index(anyString(), anyString(), any());
        assertThatThrownBy(() -> service.create(request(HostDefenseItem.BRUTE_FORCE)))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM brute_force_attacks", Long.class)).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            ",\"findingType\":\"NOT_A_TABLE\",\"hostIp\":\"10.20.10.11\",\"finding\":{}",
            ",\"findingType\":\"ROOTKIT\",\"hostIp\":\"10.20.10.11\",\"finding\":{}",
            ",\"findingType\":\"BRUTE_FORCE\",\"hostIp\":\"10.20.10.11\",\"finding\":{\"sourceIp\":\"192.0.2.1\",\"serviceName\":\"SSH\",\"attemptCount\":-1}",
            ",\"findingType\":\"BRUTE_FORCE\",\"hostIp\":\"10.20.10.11\",\"finding\":{\"sourceIp\":\"192.0.2.1\",\"serviceName\":\"SSH\",\"attemptCount\":1,\"servicePort\":70000}"
    })
    void rejectsIncompleteOrInvalidDetailsBeforeWriting(String fields) throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new HostDefenseAlertController(service)).build();
        mvc.perform(post("/vulnerability-alerts").contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"OTHER\",\"severity\":\"HIGH\",\"title\":\"selftest\"" + fields + "}"))
                .andExpect(status().isBadRequest());
        org.mockito.Mockito.verifyNoInteractions(documentStore);
    }

    private HostDefenseAlertRequest request(HostDefenseItem item) throws Exception {
        String finding = switch (item) {
            case BRUTE_FORCE -> "{\"sourceIp\":\"192.0.2.8\",\"serviceName\":\"SSH\",\"servicePort\":22,\"accountName\":\"selftest\",\"attemptCount\":12}";
            case ILLEGAL_IP_LOGIN -> "{\"sourceIp\":\"192.0.2.8\",\"authType\":\"PASSWORD\"}";
            case ILLEGAL_ACCOUNT_LOGIN -> "{\"accountName\":\"selftest\",\"accountReason\":\"DISABLED\"}";
            case REVERSE_SHELL -> "{\"processName\":\"selftest\",\"processId\":100,\"remoteIp\":\"192.0.2.8\",\"remotePort\":4444}";
            case ROOTKIT -> "{\"rootkitName\":\"selftest\",\"rootkitType\":\"TEST\",\"kernelModule\":\"selftest-module\"}";
            case DDOS -> "{\"attackType\":\"TEST\",\"protocol\":\"TCP\",\"targetPort\":443,\"packetsPerSecond\":100,\"bandwidthMbps\":1.5}";
            case APPLICATION_WHITELIST -> "{\"processName\":\"selftest\",\"action\":\"BLOCKED\",\"publisher\":\"selftest-publisher\"}";
            case EXTERNAL_DEVICE -> "{\"deviceType\":\"USB\",\"deviceId\":\"selftest-usb\",\"action\":\"BLOCKED\"}";
            case PING_ATTACK -> "{\"icmpType\":\"ECHO_REQUEST\",\"packetSize\":64,\"packetCount\":100,\"thresholdPerSecond\":10,\"action\":\"RATE_LIMITED\"}";
            case BUFFER_OVERFLOW -> "{\"processName\":\"selftest\",\"processId\":100,\"targetModule\":\"selftest-module\"}";
            case DISK_FORMAT -> "{\"devicePath\":\"/dev/selftest\",\"commandLine\":\"not executed\"}";
            case PROCESS_PROTECTION -> "{\"protectedProcess\":\"sshd\",\"protectedProcessId\":100,\"operation\":\"TERMINATE_ATTEMPT\",\"processName\":\"selftest\"}";
        };
        return JSON.readValue("""
                {"type":"SOFTWARE","severity":"CRITICAL","title":"OpenSSH RCE","description":"Self-test",
                 "cveId":"CVE-2024-6387","cvssScore":8.1,"hostname":"worker-01",
                 "affectedComponent":"openssh 9.2","fixSuggestion":"upgrade to 9.8",
                 "discoveredAt":"2026-12-24T01:00:00Z","hostIp":"10.20.10.11",
                 "findingType":"%s","finding":%s}
                """.formatted(item.name(), finding), HostDefenseAlertRequest.class);
    }
}
