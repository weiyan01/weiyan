package com.agentstudy.resource.host;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import jakarta.persistence.EntityManager;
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

    @Autowired
    private EntityManager entityManager;

    /** 确认主机字段及创建、更新时间可从数据库往返读取。 */
    @Test
    void persistsHostInformationAndTimestamps() {
        Host saved = hostRepository.saveAndFlush(new Host(
                "worker-01", "192.0.2.10", "Linux", "ACTIVE", "web-tier", List.of("production", "web")));

        Host loaded = hostRepository.findById(saved.getId()).orElseThrow();
        assertThat(loaded.getHostname()).isEqualTo("worker-01");
        assertThat(loaded.getIpAddress()).isEqualTo("192.0.2.10");
        assertThat(loaded.getOperatingSystem()).isEqualTo("Linux");
        assertThat(loaded.getStatus()).isEqualTo("ACTIVE");
        assertThat(loaded.getCreatedAt()).isNotNull();
        assertThat(loaded.getUpdatedAt()).isNotNull();
    }

    /** 确认分组与多个标签写入数据库，标签以分号拼接存储。 */
    @Test
    void persistsHostGroupAndSemicolonSeparatedTags() {
        hostRepository.saveAndFlush(new Host(
                "worker-02", "192.0.2.11", "Linux", "ACTIVE", "db-tier",
                List.of("production", "database")));

        String storedTags = (String) entityManager
                .createNativeQuery("select tags from hosts where hostname = 'worker-02'")
                .getSingleResult();
        assertThat(storedTags).isEqualTo("production;database");

        Host loaded = hostRepository.findAll().stream()
                .filter(host -> "worker-02".equals(host.getHostname()))
                .findFirst()
                .orElseThrow();
        assertThat(loaded.getHostGroup()).isEqualTo("db-tier");
        assertThat(loaded.getTags()).containsExactly("production", "database");
    }

    /** 确认重复、带空白或分号字符串形式的标签会被规范化后保存。 */
    @Test
    void normalizesTagsBeforePersisting() {
        Host saved = hostRepository.saveAndFlush(new Host(
                "worker-03", "192.0.2.12", "Linux", "ACTIVE", null,
                List.of(" web ; prod ", "web", "", " ")));

        Host loaded = hostRepository.findById(saved.getId()).orElseThrow();
        assertThat(loaded.getHostGroup()).isNull();
        assertThat(loaded.getTags()).containsExactly("web", "prod");
    }
}