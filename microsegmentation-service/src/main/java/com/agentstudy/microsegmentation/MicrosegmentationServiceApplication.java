package com.agentstudy.microsegmentation;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** 微隔离告警写入服务的 Spring Boot 启动入口；服务只负责持久化告警。 */
@SpringBootApplication
public class MicrosegmentationServiceApplication {

    /** 启动微隔离告警写入服务。 */
    public static void main(String[] args) {
        SpringApplication.run(MicrosegmentationServiceApplication.class, args);
    }
}
