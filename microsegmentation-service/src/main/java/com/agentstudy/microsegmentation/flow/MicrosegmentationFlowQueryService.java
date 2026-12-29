package com.agentstudy.microsegmentation.flow;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 查询全部状态的真实流量明细，图形与表格使用同一份数据。 */
@Service
public class MicrosegmentationFlowQueryService {
    private static final Logger LOGGER = LoggerFactory.getLogger(MicrosegmentationFlowQueryService.class);

    private final MicrosegmentationFlowRepository repository;

    public MicrosegmentationFlowQueryService(MicrosegmentationFlowRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<MicrosegmentationFlowResponse> findAll() {
        return repository.findAll(Sort.by(Sort.Order.desc("detectedAt"), Sort.Order.asc("id")))
                .stream().map(flow -> {
                    FlowTrafficType type;
                    try {
                        type = FlowTrafficType.classify(flow.getSourceIp(), flow.getDestinationIp());
                    } catch (IllegalArgumentException exception) {
                        LOGGER.warn("Flow {} has an invalid IP endpoint; retained as UNKNOWN", flow.getId());
                        type = FlowTrafficType.UNKNOWN;
                    }
                    return MicrosegmentationFlowResponse.from(flow, type);
                }).toList();
    }
}
