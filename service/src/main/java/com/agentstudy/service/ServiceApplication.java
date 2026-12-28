package com.agentstudy.service;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** 业务服务的 Spring Boot 启动入口。 */
@SpringBootApplication
public class ServiceApplication {

    /** 启动业务服务及其基础设施集成组件。 */
    public static void main(String[] args) {
        SpringApplication.run(ServiceApplication.class, args);
    }
}
