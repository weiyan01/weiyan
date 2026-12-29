package com.agentstudy.hostdefense.finding;

import com.agentstudy.common.finding.HostFindingQuery;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 提供主机视角的防御统计，不改变原有告警写入 API。 */
@RestController
@RequestMapping("/host-defense")
public class HostDefenseQueryController {
    private final HostDefenseQueryService queryService;

    public HostDefenseQueryController(HostDefenseQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping("/hosts")
    public HostFindingQuery.Overview<HostDefenseItem> hosts(@RequestParam(required = false) HostDefenseItem item) {
        return queryService.overview(item);
    }
}
