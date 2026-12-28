package com.agentstudy.microsegmentation;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import com.agentstudy.common.elasticsearch.ElasticsearchDocumentStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 为微隔离服务注入共享 Elasticsearch 文档存储工具。 */
@Configuration
public class ElasticsearchConfiguration {

    /** 使用自动配置的 ES 客户端创建公共存储 Bean。 */
    @Bean
    ElasticsearchDocumentStore elasticsearchDocumentStore(ElasticsearchClient client) {
        return new ElasticsearchDocumentStore(client);
    }
}
