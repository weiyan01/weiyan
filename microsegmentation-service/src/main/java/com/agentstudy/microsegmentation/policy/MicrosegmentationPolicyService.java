package com.agentstudy.microsegmentation.policy;

import java.net.InetAddress;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** 实现策略的增删改查与业务校验；只维护策略定义，不执行网络隔离。 */
@Service
@Transactional
public class MicrosegmentationPolicyService {

    private final MicrosegmentationPolicyRepository policyRepository;

    public MicrosegmentationPolicyService(MicrosegmentationPolicyRepository policyRepository) {
        this.policyRepository = policyRepository;
    }

    /** 按类型（黑名单在前）与名称排序返回全部策略。 */
    @Transactional(readOnly = true)
    public List<MicrosegmentationPolicyResponse> findAll() {
        return policyRepository.findAll(Sort.by(Sort.Order.asc("type"), Sort.Order.asc("name")))
                .stream().map(MicrosegmentationPolicyResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public MicrosegmentationPolicyResponse findById(UUID id) {
        return MicrosegmentationPolicyResponse.from(findPolicy(id));
    }

    /** 校验策略语义后保存；重名返回 HTTP 409。 */
    public MicrosegmentationPolicyResponse create(MicrosegmentationPolicyRequest request) {
        validate(request);
        String name = request.name().trim();
        if (policyRepository.existsByName(name)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A policy with this name already exists");
        }
        MicrosegmentationPolicy policy = new MicrosegmentationPolicy(
                name,
                request.type(),
                request.sourceType(),
                request.sourceValue().trim(),
                request.destinationType(),
                request.destinationValue().trim(),
                canonicalService(request.service()),
                request.port(),
                request.activeFrom(),
                request.activeTo(),
                request.frequencyLimit(),
                request.frequencyWindowSeconds(),
                request.enabled() == null || request.enabled(),
                request.description());
        return MicrosegmentationPolicyResponse.from(policyRepository.save(policy));
    }

    /** 更新前校验语义并排除其他策略的重名。 */
    public MicrosegmentationPolicyResponse update(UUID id, MicrosegmentationPolicyRequest request) {
        MicrosegmentationPolicy policy = findPolicy(id);
        validate(request);
        String name = request.name().trim();
        if (policyRepository.existsByNameAndIdNot(name, id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A policy with this name already exists");
        }
        policy.update(
                name,
                request.type(),
                request.sourceType(),
                request.sourceValue().trim(),
                request.destinationType(),
                request.destinationValue().trim(),
                canonicalService(request.service()),
                request.port(),
                request.activeFrom(),
                request.activeTo(),
                request.frequencyLimit(),
                request.frequencyWindowSeconds(),
                request.enabled() == null || request.enabled(),
                request.description());
        return MicrosegmentationPolicyResponse.from(policyRepository.save(policy));
    }

    /** 启用或停用策略；停用后策略仅展示定义，不再参与流量匹配。 */
    public MicrosegmentationPolicyResponse setEnabled(UUID id, boolean enabled) {
        MicrosegmentationPolicy policy = findPolicy(id);
        policy.setEnabled(enabled);
        return MicrosegmentationPolicyResponse.from(policyRepository.save(policy));
    }

    /** 删除已存在的策略；缺失 ID 映射为 HTTP 404。 */
    public void delete(UUID id) {
        policyRepository.delete(findPolicy(id));
    }

    /**
     * 端点、规则、时间段与频次的语义校验：
     * IP 端点必须是字面量地址，分组端点必须是 hosts.host_group 中的分组名；
     * 端口与服务名必须二选一，服务名必须能在目录中解析。
     */
    private void validate(MicrosegmentationPolicyRequest request) {
        validateEndpoint(request.sourceType(), request.sourceValue(), "sourceValue");
        validateEndpoint(request.destinationType(), request.destinationValue(), "destinationValue");
        boolean hasPort = request.port() != null;
        boolean hasService = request.service() != null && !request.service().isBlank();
        if (hasPort == hasService) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Exactly one of port or service must be provided");
        }
        if (hasService && NetworkService.resolve(request.service()).isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Unknown service name: " + request.service().trim());
        }
        validateTimeWindow(request.activeFrom(), request.activeTo());
        validateFrequency(request.frequencyLimit(), request.frequencyWindowSeconds());
    }

    private void validateEndpoint(PolicyEndpointType type, String value, String field) {
        if (type != PolicyEndpointType.IP) {
            return;
        }
        try {
            InetAddress.ofLiteral(value.trim());
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " must be an IP literal");
        }
    }

    private void validateTimeWindow(LocalTime activeFrom, LocalTime activeTo) {
        if (activeFrom == null && activeTo == null) {
            return;
        }
        if (activeFrom == null || activeTo == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "activeFrom and activeTo must be provided together");
        }
        if (activeFrom.equals(activeTo)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "activeFrom and activeTo must differ");
        }
    }

    private void validateFrequency(Integer frequencyLimit, Integer frequencyWindowSeconds) {
        if (frequencyLimit == null && frequencyWindowSeconds == null) {
            return;
        }
        if (frequencyLimit == null || frequencyWindowSeconds == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "frequencyLimit and frequencyWindowSeconds must be provided together");
        }
    }

    private String canonicalService(String service) {
        if (service == null || service.isBlank()) {
            return null;
        }
        return NetworkService.resolve(service).map(NetworkService::name).orElse(null);
    }

    private MicrosegmentationPolicy findPolicy(UUID id) {
        return policyRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Policy not found"));
    }
}