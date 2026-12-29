package com.agentstudy.microsegmentation.flow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import com.agentstudy.microsegmentation.MicrosegmentationAlertSeverity;
import com.agentstudy.microsegmentation.MicrosegmentationAlertType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** 使用内存数据库验证微隔离流量明细按主机 IP 与网络端点持久化并可检索。 */
@DataJpaTest
@Import(MicrosegmentationFlowQueryService.class)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:microsegmentation-test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class MicrosegmentationFlowRepositoryTests {

    private static final String HOST_IP = "192.0.2.30";

    private static final String SOURCE_IP = "192.0.2.30";

    private static final String DESTINATION_IP = "198.51.100.40";

    @Autowired
    private MicrosegmentationFlowRepository flowRepository;

    @Autowired
    private MicrosegmentationFlowQueryService queryService;

    @ParameterizedTest
    @CsvSource({
            "10.0.0.1, 192.168.1.2, EAST_WEST",
            "172.16.0.1, 172.31.255.255, EAST_WEST",
            "172.15.255.255, 172.16.0.1, INTERNET",
            "172.32.0.1, 10.0.0.1, INTERNET",
            "192.168.1.1, 8.8.8.8, INTERNET",
            "8.8.8.8, 10.0.0.1, INTERNET",
            "8.8.8.8, 1.1.1.1, INTERNET",
            "fc00::1, fd00::2, EAST_WEST",
            "fd00::1, 2001:4860:4860::8888, INTERNET",
            "fe80::1, fd00::2, EAST_WEST",
            "::1, 10.0.0.1, EAST_WEST",
            "169.254.1.1, 192.168.1.1, EAST_WEST",
            "::ffff:192.168.1.1, fd00::1, EAST_WEST"
    })
    void classifiesLiteralAddressesWithoutChangingFlowDirection(
            String source, String destination, FlowTrafficType expected) {
        assertThat(FlowTrafficType.classify(source, destination)).isEqualTo(expected);
    }

    @Test
    void queryPreservesRawFieldsAllStatusesAndInvalidIpRecords() throws Exception {
        Instant now = Instant.parse("2026-12-28T02:00:00Z");
        MicrosegmentationFlow internal = flowRepository.saveAndFlush(new MicrosegmentationFlow(
                "10.20.10.11", MicrosegmentationAlertSeverity.MEDIUM, now,
                MicrosegmentationAlertType.OTHER, "10.20.10.11", "fd00::1",
                null, 0, null, "OUTBOUND", "test-policy", null, "test-description"));
        MicrosegmentationFlow blocked = new MicrosegmentationFlow(
                "10.20.10.11", MicrosegmentationAlertSeverity.HIGH, now.plusSeconds(1),
                MicrosegmentationAlertType.TRAFFIC_BLOCKED, "8.8.8.8", "10.20.10.11",
                49152, 443, "TCP", "INBOUND", "test-policy", "BLOCKED", null);
        blocked.markBlocked();
        flowRepository.saveAndFlush(blocked);
        MicrosegmentationFlow invalid = flowRepository.saveAndFlush(new MicrosegmentationFlow(
                "10.20.10.11", MicrosegmentationAlertSeverity.LOW, now.minusSeconds(1),
                MicrosegmentationAlertType.OTHER, "not-an-ip", "10.20.10.11",
                null, null, null, null, null, null, null));

        var records = queryService.findAll();
        assertThat(records).hasSize(3);
        assertThat(records.getFirst().id()).isEqualTo(blocked.getId());
        assertThat(records.getFirst().status()).isEqualTo(FlowStatus.BLOCKED);
        assertThat(records.getFirst().trafficType()).isEqualTo(FlowTrafficType.INTERNET);
        assertThat(records).filteredOn(record -> record.id().equals(internal.getId()))
                .singleElement().satisfies(record -> {
                    assertThat(record.trafficType()).isEqualTo(FlowTrafficType.EAST_WEST);
                    assertThat(record.direction()).isEqualTo("OUTBOUND");
                    assertThat(record.sourcePort()).isNull();
                    assertThat(record.destinationPort()).isZero();
                    assertThat(record.protocol()).isNull();
                    assertThat(record.description()).isEqualTo("test-description");
                    assertThat(record.detectedAt()).isEqualTo(now);
                    assertThat(record.createdAt()).isEqualTo(internal.getCreatedAt());
                });
        assertThat(records).filteredOn(record -> record.id().equals(invalid.getId()))
                .singleElement().satisfies(record -> {
                    assertThat(record.sourceIp()).isEqualTo("not-an-ip");
                    assertThat(record.trafficType()).isEqualTo(FlowTrafficType.UNKNOWN);
                });
        assertThatThrownBy(() -> FlowTrafficType.classify("not-an-ip", "10.0.0.1"))
                .isInstanceOf(IllegalArgumentException.class);
        var mvc = MockMvcBuilders.standaloneSetup(new MicrosegmentationFlowController(queryService)).build();
        mvc.perform(get("/microsegmentation/flows"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].sourcePort").value(49152))
                .andExpect(jsonPath("$[0].destinationPort").value(443))
                .andExpect(jsonPath("$[0].direction").value("INBOUND"))
                .andExpect(jsonPath("$[0].status").value("BLOCKED"));
    }

    @Test
    void returnsAnEmptyListForAnEmptyDatabaseTable() {
        assertThat(queryService.findAll()).isEmpty();
    }

    /** 确认流量明细能按主机 IP 写入并读取，且时间戳、默认状态正确。 */
    @Test
    void storesFlowForHostIp() {
        Instant detectedAt = Instant.parse("2026-12-28T02:00:00Z");
        MicrosegmentationFlow flow = new MicrosegmentationFlow(
                HOST_IP,
                MicrosegmentationAlertSeverity.HIGH,
                detectedAt,
                MicrosegmentationAlertType.UNAUTHORIZED_CONNECTION,
                SOURCE_IP,
                DESTINATION_IP,
                49_152,
                5432,
                "TCP",
                "OUTBOUND",
                "deny-db-access",
                "BLOCKED",
                null);
        flow.markBlocked();
        flowRepository.saveAndFlush(flow);

        assertThat(flowRepository.findByHostIp(HOST_IP))
                .singleElement()
                .satisfies(record -> {
                    assertThat(record.getId()).isNotNull();
                    assertThat(record.getSourceIp()).isEqualTo(SOURCE_IP);
                    assertThat(record.getDestinationIp()).isEqualTo(DESTINATION_IP);
                    assertThat(record.getSourcePort()).isEqualTo(49_152);
                    assertThat(record.getDestinationPort()).isEqualTo(5432);
                    assertThat(record.getProtocol()).isEqualTo("TCP");
                    assertThat(record.getPolicyName()).isEqualTo("deny-db-access");
                    assertThat(record.getStatus()).isEqualTo(FlowStatus.BLOCKED);
                    assertThat(record.getDetectedAt()).isEqualTo(detectedAt);
                    assertThat(record.getCreatedAt()).isNotNull();
                    assertThat(record.getUpdatedAt()).isNotNull();
                });
    }

    /** 确认可按来源与目的 IP 检索连接，且不混入其他主机记录。 */
    @Test
    void findsFlowsByEndpoints() {
        flowRepository.saveAndFlush(new MicrosegmentationFlow(
                "192.0.2.31",
                MicrosegmentationAlertSeverity.LOW,
                null,
                MicrosegmentationAlertType.OTHER,
                "203.0.113.5",
                "203.0.113.6",
                null,
                null,
                null,
                null,
                null,
                null,
                null));

        assertThat(flowRepository.findByHostIp(HOST_IP)).isEmpty();
        assertThat(flowRepository.findBySourceIpAndDestinationIp("203.0.113.5", "203.0.113.6")).hasSize(1);
    }
}