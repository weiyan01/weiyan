package com.agentstudy.compliance.finding;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 提供主机视角的合规统计接口，不改变原有告警接收入口。 */
@RestController
@RequestMapping("/compliance")
public class ComplianceQueryController {

    private final ComplianceQueryService queryService;

    public ComplianceQueryController(ComplianceQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping("/hosts")
    public ComplianceOverview hosts(@RequestParam(required = false) ComplianceItem item) {
        return queryService.overview(item);
    }
}
