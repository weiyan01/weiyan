package com.agentstudy.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** 静态配置路由的 Spring Cloud Gateway 启动入口。 */
@SpringBootApplication
public class GatewayApplication {

    /** 启动 API 网关及其路由配置。 */
    public static void main(String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }
}
