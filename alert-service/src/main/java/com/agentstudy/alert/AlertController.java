package com.agentstudy.alert;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 提供告警只读查询接口，不在此服务中创建或修改告警。 */
@RestController
@RequestMapping("/alerts")
public class AlertController {

    private final AlertService alertService;

    public AlertController(AlertService alertService) {
        this.alertService = alertService;
    }

    /** 按可选关键字分页搜索告警。 */
    @GetMapping
    public AlertSearchResponse search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return alertService.search(q, category, page, size);
    }

    /** 按 ES 文档 ID 查询单条告警。 */
    @GetMapping("/{id}")
    public AlertDocument findById(@PathVariable String id) {
        return alertService.findById(id);
    }
}
