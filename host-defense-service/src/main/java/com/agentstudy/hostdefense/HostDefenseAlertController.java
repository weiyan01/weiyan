package com.agentstudy.hostdefense;

import java.net.URI;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 接收外部提交的主机防御/漏洞告警并委托服务层写入索引。 */
@RestController
@RequestMapping("/vulnerability-alerts")
public class HostDefenseAlertController {

    private final HostDefenseAlertService alertService;

    public HostDefenseAlertController(HostDefenseAlertService alertService) {
        this.alertService = alertService;
    }

    /** 校验请求后写入告警，并返回 201 与新告警的查询位置。 */
    @PostMapping
    public ResponseEntity<HostDefenseAlertResponse> create(@Valid @RequestBody HostDefenseAlertRequest request) {
        HostDefenseAlertResponse response = alertService.create(request);
        return ResponseEntity.created(URI.create("/alerts/" + response.id())).body(response);
    }
}
