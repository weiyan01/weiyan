package com.agentstudy.resource;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** 主机资源管理服务的 Spring Boot 启动入口。 */
@SpringBootApplication
public class ResourceServiceApplication {

    /** 启动主机资源管理服务及其自动配置组件。 */
    public static void main(String[] args) {
        SpringApplication.run(ResourceServiceApplication.class, args);
    }
}
