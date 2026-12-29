package com.agentstudy.resource.host;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

/** 验证主机请求既能接收标签数组，也能接收分号拼接的单个字符串。 */
class HostRequestTests {

    private final ObjectMapper objectMapper = new ObjectMapper();

    private static final String BASE_JSON = """
            {"hostname":"worker-01","ipAddress":"192.0.2.10","operatingSystem":"Linux","status":"ACTIVE",%s}
            """;

    /** 数组形式直接映射为多个标签。 */
    @Test
    void readsTagsFromArray() throws Exception {
        HostRequest request = objectMapper.readValue(
                BASE_JSON.formatted("\"hostGroup\":\"web-tier\",\"tags\":[\"prod\",\"web\"]"),
                HostRequest.class);

        assertThat(request.hostGroup()).isEqualTo("web-tier");
        assertThat(request.tags()).containsExactly("prod", "web");
    }

    /** 单个分号字符串会被视为一个待规范化的标签来源。 */
    @Test
    void readsTagsFromSingleSemicolonString() throws Exception {
        HostRequest request = objectMapper.readValue(
                BASE_JSON.formatted("\"hostGroup\":\"web-tier\",\"tags\":\"prod;web\""),
                HostRequest.class);

        assertThat(request.tags()).containsExactly("prod;web");
    }

    /** 省略分组和标签时两者均为空。 */
    @Test
    void allowsMissingGroupAndTags() throws Exception {
        HostRequest request = objectMapper.readValue(
                BASE_JSON.formatted("\"hostGroup\":null,\"tags\":null"),
                HostRequest.class);

        assertThat(request.hostGroup()).isNull();
        assertThat(request.tags()).isNull();
    }
}