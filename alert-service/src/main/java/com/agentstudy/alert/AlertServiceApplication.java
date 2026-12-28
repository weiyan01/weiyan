package com.agentstudy.alert;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** 只读告警查询服务的 Spring Boot 启动入口。 */
@SpringBootApplication
public class AlertServiceApplication {

    /** 启动告警查询服务及其自动配置组件。 */
    public static void main(String[] args) {
        SpringApplication.run(AlertServiceApplication.class, args);
    }
}
