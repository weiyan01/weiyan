package com.agentstudy.compliance;

import java.net.URI;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 接收外部提交的合规/入侵告警，并委托服务层写入共享告警索引。 */
@RestController
@RequestMapping("/intrusion-alerts")
public class ComplianceAlertController {

    private final ComplianceAlertService alertService;

    public ComplianceAlertController(ComplianceAlertService alertService) {
        this.alertService = alertService;
    }

    /** 校验告警请求，写入成功后返回 201 和可查询的告警位置。 */
    @PostMapping
    public ResponseEntity<ComplianceAlertResponse> create(@Valid @RequestBody ComplianceAlertRequest request) {
        ComplianceAlertResponse response = alertService.create(request);
        return ResponseEntity.created(URI.create("/alerts/" + response.id())).body(response);
    }
}
