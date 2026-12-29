package com.agentstudy.alert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import com.agentstudy.common.elasticsearch.ElasticsearchDocument;
import com.agentstudy.common.elasticsearch.ElasticsearchDocumentStore;
import com.agentstudy.common.elasticsearch.ElasticsearchSearchResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** 验证告警查询只读行为、结果映射及分页边界校验。 */
@ExtendWith(MockitoExtension.class)
class AlertServiceTests {

    @Mock
    private ElasticsearchDocumentStore documentStore;

    /** 查询时使用配置索引，并保留文档 ID、source 和总命中数。 */
    @Test
    void searchesConfiguredIndexAndReturnsAlertData() throws Exception {
        when(documentStore.search(eq("alerts-test"), any(Query.class), eq(Object.class), eq(0), eq(20)))
                .thenReturn(new ElasticsearchSearchResult<>(
                        1,
                        List.of(new ElasticsearchDocument<>("alert-1", Map.of("severity", "high")))));
        AlertService service = new AlertService(documentStore, "alerts-test");

        AlertSearchResponse response = service.search(null, 0, 20);

        assertThat(response.totalHits()).isEqualTo(1);
        assertThat(response.alerts()).containsExactly(
                new AlertDocument("alert-1", Map.of("severity", "high")));
        verify(documentStore).search(eq("alerts-test"), any(Query.class), eq(Object.class), eq(0), eq(20));
        verifyNoMoreInteractions(documentStore);
    }

    /** 按 ID 查询告警时不触发任何写操作。 */
    @Test
    void findsAlertByIdWithoutWriting() throws Exception {
        when(documentStore.get("alerts", "alert-1", Object.class))
                .thenReturn(Optional.of(new ElasticsearchDocument<>("alert-1", Map.of("status", "OPEN"))));
        AlertService service = new AlertService(documentStore, "alerts");

        AlertDocument alert = service.findById("alert-1");

        assertThat(alert).isEqualTo(new AlertDocument("alert-1", Map.of("status", "OPEN")));
        verify(documentStore).get("alerts", "alert-1", Object.class);
        verifyNoMoreInteractions(documentStore);
    }

    /** 在请求超出 ES 结果窗口时提前拒绝，避免访问存储层。 */
    @Test
    void rejectsPagesOutsideElasticsearchResultWindow() {
        AlertService service = new AlertService(documentStore, "alerts");

        assertThatThrownBy(() -> service.search(null, 100, 100))
                .isInstanceOfSatisfying(
                        ResponseStatusException.class,
                        exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        verifyNoInteractions(documentStore);
    }

    /** 分类条件必须进入 ES 查询，而不是对当前页结果做前端过滤。 */
    @Test
    void filtersCategoryBeforePagination() throws Exception {
        when(documentStore.search(eq("alerts"), any(Query.class), eq(Object.class), eq(20), eq(20)))
                .thenReturn(new ElasticsearchSearchResult<>(0, List.of()));
        AlertService service = new AlertService(documentStore, "alerts");
        service.search("test", "MICROSEGMENTATION", 1, 20);
        ArgumentCaptor<Query> query = ArgumentCaptor.forClass(Query.class);
        verify(documentStore).search(eq("alerts"), query.capture(), eq(Object.class), eq(20), eq(20));
        assertThat(query.getValue().bool().filter().getFirst().match().field()).isEqualTo("category");
        assertThat(query.getValue().bool().filter().getFirst().match().query().stringValue())
                .isEqualTo("MICROSEGMENTATION");
        assertThat(query.getValue().bool().must().getFirst().simpleQueryString().query()).isEqualTo("test");
    }

    @Test
    void rejectsUnsupportedCategory() {
        AlertService service = new AlertService(documentStore, "alerts");
        assertThatThrownBy(() -> service.search(null, "UNKNOWN", 0, 20))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        verifyNoInteractions(documentStore);
    }
}
