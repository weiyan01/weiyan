package com.agentstudy.alert;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import com.agentstudy.common.elasticsearch.ElasticsearchDocumentStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 将公共 Elasticsearch 文档存储工具注册为本服务可注入的 Bean。 */
@Configuration
public class ElasticsearchConfiguration {

    /** 复用 Spring Boot 创建的 ES 客户端构造共享读写封装。 */
    @Bean
    ElasticsearchDocumentStore elasticsearchDocumentStore(ElasticsearchClient client) {
        return new ElasticsearchDocumentStore(client);
    }
}
