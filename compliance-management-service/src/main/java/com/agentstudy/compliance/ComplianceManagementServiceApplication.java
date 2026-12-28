package com.agentstudy.compliance;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** 合规管理服务的 Spring Boot 启动入口。 */
@SpringBootApplication
public class ComplianceManagementServiceApplication {

    /** 启动合规管理服务及其自动配置组件。 */
    public static void main(String[] args) {
        SpringApplication.run(ComplianceManagementServiceApplication.class, args);
    }
}
