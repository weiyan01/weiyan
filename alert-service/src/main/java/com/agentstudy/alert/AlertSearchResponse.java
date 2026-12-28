package com.agentstudy.alert;

import java.util.List;

/** 告警分页查询结果，包含文档列表、总命中数和分页参数。 */
public record AlertSearchResponse(
        List<AlertDocument> alerts,
        long totalHits,
        int page,
        int size) {

    public AlertSearchResponse {
        // 返回不可变快照，避免响应创建后列表被调用方修改。
        alerts = List.copyOf(alerts);
    }
}
