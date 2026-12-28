package com.agentstudy.resource.host;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.TestPropertySource;

/** 使用内存数据库验证主机实体持久化和生命周期时间戳。 */
@DataJpaTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:resource-test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class HostRepositoryTests {

    @Autowired
    private HostRepository hostRepository;

    /** 确认主机字段及创建、更新时间可从数据库往返读取。 */
    @Test
    void persistsHostInformationAndTimestamps() {
        Host saved = hostRepository.saveAndFlush(
                new Host("worker-01", "192.0.2.10", "Linux", "ACTIVE"));

        Host loaded = hostRepository.findById(saved.getId()).orElseThrow();
        assertThat(loaded.getHostname()).isEqualTo("worker-01");
        assertThat(loaded.getIpAddress()).isEqualTo("192.0.2.10");
        assertThat(loaded.getOperatingSystem()).isEqualTo("Linux");
        assertThat(loaded.getStatus()).isEqualTo("ACTIVE");
        assertThat(loaded.getCreatedAt()).isNotNull();
        assertThat(loaded.getUpdatedAt()).isNotNull();
    }
}