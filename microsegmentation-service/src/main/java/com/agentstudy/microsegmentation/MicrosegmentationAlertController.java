package com.agentstudy.microsegmentation;

import java.net.URI;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 接收调用方生成的微隔离告警，不执行检测、策略判定或网络隔离。 */
@RestController
@RequestMapping("/microsegmentation-alerts")
public class MicrosegmentationAlertController {

    private final MicrosegmentationAlertService alertService;

    public MicrosegmentationAlertController(MicrosegmentationAlertService alertService) {
        this.alertService = alertService;
    }

    /** 校验告警数据并写入索引，成功后返回 201 和告警查询位置。 */
    @PostMapping
    public ResponseEntity<MicrosegmentationAlertResponse> create(
            @Valid @RequestBody MicrosegmentationAlertRequest request) {
        MicrosegmentationAlertResponse response = alertService.create(request);
        return ResponseEntity.created(URI.create("/alerts/" + response.id())).body(response);
    }
}
