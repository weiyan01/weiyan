package com.agentstudy.microsegmentation.policy;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 提供黑白名单策略的维护与判定入口，不执行实际网络隔离。 */
@RestController
@RequestMapping("/microsegmentation/policies")
public class MicrosegmentationPolicyController {

    private final MicrosegmentationPolicyService policyService;

    private final PolicyEvaluationService evaluationService;

    public MicrosegmentationPolicyController(
            MicrosegmentationPolicyService policyService,
            PolicyEvaluationService evaluationService) {
        this.policyService = policyService;
        this.evaluationService = evaluationService;
    }

    @GetMapping
    public List<MicrosegmentationPolicyResponse> policies() {
        return policyService.findAll();
    }

    @GetMapping("/{id}")
    public MicrosegmentationPolicyResponse policy(@PathVariable UUID id) {
        return policyService.findById(id);
    }

    @PostMapping
    public ResponseEntity<MicrosegmentationPolicyResponse> create(
            @Valid @RequestBody MicrosegmentationPolicyRequest request) {
        MicrosegmentationPolicyResponse response = policyService.create(request);
        return ResponseEntity.created(URI.create("/microsegmentation/policies/" + response.id())).body(response);
    }

    @PutMapping("/{id}")
    public MicrosegmentationPolicyResponse update(
            @PathVariable UUID id,
            @Valid @RequestBody MicrosegmentationPolicyRequest request) {
        return policyService.update(id, request);
    }

    /** 启用或停用一条策略：启用时参与流量标记，停用时只展示策略。 */
    @PatchMapping("/{id}/enabled")
    public MicrosegmentationPolicyResponse setEnabled(
            @PathVariable UUID id,
            @Valid @RequestBody MicrosegmentationPolicyEnabledRequest request) {
        return policyService.setEnabled(id, request.enabled());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        policyService.delete(id);
        return ResponseEntity.noContent().build();
    }

    /** 判定一次访问是否被现有策略允许；未命中任何策略时默认拒绝。 */
    @PostMapping("/evaluate")
    public PolicyEvaluationResponse evaluate(@Valid @RequestBody PolicyEvaluationRequest request) {
        return evaluationService.evaluate(request);
    }
}