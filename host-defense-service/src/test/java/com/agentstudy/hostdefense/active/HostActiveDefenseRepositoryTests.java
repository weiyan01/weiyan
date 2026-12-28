package com.agentstudy.hostdefense.active;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import com.agentstudy.hostdefense.HostDefenseAlertSeverity;
import com.agentstudy.hostdefense.intrusion.IntrusionStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.TestPropertySource;

/** 使用内存数据库验证七类主动防御记录均按主机 IP 持久化并可检索。 */
@DataJpaTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:host-active-defense-test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class HostActiveDefenseRepositoryTests {

    private static final String HOST_IP = "192.0.2.20";

    private static final String OTHER_HOST_IP = "192.0.2.21";

    @Autowired
    private DdosAttackDefenseRepository ddosAttackDefenseRepository;

    @Autowired
    private ApplicationWhitelistViolationRepository applicationWhitelistViolationRepository;

    @Autowired
    private ExternalDeviceControlRepository externalDeviceControlRepository;

    @Autowired
    private PingAttackDefenseRepository pingAttackDefenseRepository;

    @Autowired
    private BufferOverflowDefenseRepository bufferOverflowDefenseRepository;

    @Autowired
    private DiskFormatBlockRepository diskFormatBlockRepository;

    @Autowired
    private ProcessProtectionEventRepository processProtectionEventRepository;

    /** 确认七类主动防御记录都能按主机 IP 写入并读取，且时间戳与默认状态正确。 */
    @Test
    void storesEveryActiveDefenseTypeForHostIp() {
        Instant detectedAt = Instant.parse("2026-12-27T10:00:00Z");

        DdosAttackDefense ddos = ddosAttackDefenseRepository.saveAndFlush(new DdosAttackDefense(
                HOST_IP, HostDefenseAlertSeverity.CRITICAL, detectedAt,
                "198.51.100.30", "SYN_FLOOD", "TCP", 443, 250_000L, 850.5, null));
        ApplicationWhitelistViolation whitelist = applicationWhitelistViolationRepository.saveAndFlush(
                new ApplicationWhitelistViolation(
                        HOST_IP, HostDefenseAlertSeverity.HIGH, detectedAt,
                        "miner.exe", "/tmp/miner.exe", "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
                        "Unknown", "BLOCKED", null));
        ExternalDeviceControl device = externalDeviceControlRepository.saveAndFlush(new ExternalDeviceControl(
                HOST_IP, HostDefenseAlertSeverity.MEDIUM, detectedAt,
                "USB_STORAGE", "SanDisk Ultra", "0781:5581", "/media/usb0", "root", "BLOCKED", null));
        PingAttackDefense ping = pingAttackDefenseRepository.saveAndFlush(new PingAttackDefense(
                HOST_IP, HostDefenseAlertSeverity.MEDIUM, detectedAt,
                "198.51.100.31", "ICMP_ECHO", 65_500, 12_000L, 1_000L, "RATE_LIMITED", null));
        BufferOverflowDefense overflow = bufferOverflowDefenseRepository.saveAndFlush(new BufferOverflowDefense(
                HOST_IP, HostDefenseAlertSeverity.CRITICAL, detectedAt,
                "httpd", 3311, "libc.so.6", "STACK_SMASH", null));
        DiskFormatBlock formatBlock = diskFormatBlockRepository.saveAndFlush(new DiskFormatBlock(
                HOST_IP, HostDefenseAlertSeverity.HIGH, detectedAt,
                "/dev/sda", "mkfs.ext4 /dev/sda", "mkfs.ext4", "root", null));
        ProcessProtectionEvent processProtection = processProtectionEventRepository.saveAndFlush(
                new ProcessProtectionEvent(
                        HOST_IP, HostDefenseAlertSeverity.HIGH, detectedAt,
                        "sshd", 1201, "KILL", "pkill", 4402, null));

        assertThat(ddosAttackDefenseRepository.findByHostIp(HOST_IP))
                .singleElement()
                .satisfies(record -> {
                    assertThat(record.getId()).isEqualTo(ddos.getId());
                    assertThat(record.getAttackType()).isEqualTo("SYN_FLOOD");
                    assertThat(record.getPacketsPerSecond()).isEqualTo(250_000L);
                    assertThat(record.getStatus()).isEqualTo(IntrusionStatus.OPEN);
                    assertThat(record.getDetectedAt()).isEqualTo(detectedAt);
                    assertThat(record.getCreatedAt()).isNotNull();
                    assertThat(record.getUpdatedAt()).isNotNull();
                });
        assertThat(applicationWhitelistViolationRepository.findByHostIp(HOST_IP))
                .singleElement()
                .satisfies(record -> {
                    assertThat(record.getId()).isEqualTo(whitelist.getId());
                    assertThat(record.getAction()).isEqualTo("BLOCKED");
                });
        assertThat(externalDeviceControlRepository.findByHostIp(HOST_IP))
                .singleElement()
                .extracting(ExternalDeviceControl::getDeviceId)
                .isEqualTo("0781:5581");
        assertThat(pingAttackDefenseRepository.findByHostIp(HOST_IP))
                .singleElement()
                .satisfies(record -> {
                    assertThat(record.getId()).isEqualTo(ping.getId());
                    assertThat(record.getPacketCount()).isEqualTo(12_000L);
                });
        assertThat(bufferOverflowDefenseRepository.findByHostIp(HOST_IP))
                .singleElement()
                .extracting(BufferOverflowDefense::getTargetModule)
                .isEqualTo("libc.so.6");
        assertThat(diskFormatBlockRepository.findByHostIp(HOST_IP))
                .singleElement()
                .satisfies(record -> {
                    assertThat(record.getId()).isEqualTo(formatBlock.getId());
                    assertThat(record.getDevicePath()).isEqualTo("/dev/sda");
                });
        assertThat(processProtectionEventRepository.findByHostIp(HOST_IP))
                .singleElement()
                .satisfies(record -> {
                    assertThat(record.getId()).isEqualTo(processProtection.getId());
                    assertThat(record.getProtectedProcess()).isEqualTo("sshd");
                });
    }

    /** 确认查询只返回目标主机 IP 的记录，不会混入其他主机的数据。 */
    @Test
    void filtersActiveDefensesByHostIp() {
        diskFormatBlockRepository.saveAndFlush(new DiskFormatBlock(
                OTHER_HOST_IP, HostDefenseAlertSeverity.LOW, null,
                "/dev/sdb", null, null, null, null));

        assertThat(diskFormatBlockRepository.findByHostIp(HOST_IP)).isEmpty();
        assertThat(diskFormatBlockRepository.findByHostIp(OTHER_HOST_IP)).hasSize(1);
    }
}