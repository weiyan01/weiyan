package com.agentstudy.microsegmentation.flow;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 提供只读流量查询，保留现有微隔离告警写入入口。 */
@RestController
@RequestMapping("/microsegmentation/flows")
public class MicrosegmentationFlowController {
    private final MicrosegmentationFlowQueryService queryService;

    public MicrosegmentationFlowController(MicrosegmentationFlowQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping
    public List<MicrosegmentationFlowResponse> flows() {
        return queryService.findAll();
    }
}
