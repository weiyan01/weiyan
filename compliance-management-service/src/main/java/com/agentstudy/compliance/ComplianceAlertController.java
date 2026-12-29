package com.agentstudy.compliance;

import java.net.URI;
import java.util.UUID;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 校验外部合规告警和分类明细，委托服务层双写 PG 与 ES。 */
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

    @PutMapping("/observations/{key}")
    public ComplianceAlertResponse observe(
            @PathVariable UUID key, @Valid @RequestBody ComplianceObservationRequest request) {
        return alertService.observe(key, request);
    }
}
