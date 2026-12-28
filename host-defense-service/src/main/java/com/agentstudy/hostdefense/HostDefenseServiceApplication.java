package com.agentstudy.hostdefense;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** 主机防御服务的 Spring Boot 启动入口。 */
@SpringBootApplication
public class HostDefenseServiceApplication {

    /** 启动主机防御服务及其自动配置组件。 */
    public static void main(String[] args) {
        SpringApplication.run(HostDefenseServiceApplication.class, args);
    }
}
