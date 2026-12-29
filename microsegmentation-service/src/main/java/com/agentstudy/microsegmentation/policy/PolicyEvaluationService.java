package com.agentstudy.microsegmentation.policy;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 依据已保存的黑白名单策略判定一次访问：
 * 先匹配启用策略的源、目的、规则与时间段，黑名单命中即拒绝；
 * 白名单命中后校验访问频次，未命中任何策略时默认拒绝。
 * 判定只读取策略与流量明细，不执行网络隔离。
 */
@Service
public class PolicyEvaluationService {

    private final PolicyMatcher matcher;

    public PolicyEvaluationService(PolicyMatcher matcher) {
        this.matcher = matcher;
    }

    @Transactional(readOnly = true)
    public PolicyEvaluationResponse evaluate(PolicyEvaluationRequest request) {
        Instant at = request.at() == null ? Instant.now() : request.at();
        String sourceIp = request.sourceIp().trim();
        String destinationIp = request.destinationIp().trim();
        ipLiteral(sourceIp, "sourceIp");
        ipLiteral(destinationIp, "destinationIp");
        int effectivePort = effectivePort(request);

        PolicyMatch match = matcher.match(sourceIp, destinationIp, effectivePort, at)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "sourceIp or destinationIp must be an IP literal"));
        List<PolicyEvaluationResponse.MatchedPolicy> summaries = match.policies().stream()
                .map(policy -> new PolicyEvaluationResponse.MatchedPolicy(
                        policy.getId(), policy.getName(), policy.getType(),
                        policy.getPort(), policy.getServiceName()))
                .toList();

        Optional<MicrosegmentationPolicy> blacklist = match.blacklist();
        if (blacklist.isPresent()) {
            return response(PolicyDecision.DENY, PolicyDecisionReason.BLACKLIST_MATCH,
                    effectivePort, match, null, at, summaries);
        }

        List<MicrosegmentationPolicy> whitelists = match.whitelists();
        if (whitelists.isEmpty()) {
            return response(PolicyDecision.DENY, PolicyDecisionReason.NO_MATCH,
                    effectivePort, match, null, at, summaries);
        }

        Long observed = null;
        for (MicrosegmentationPolicy policy : whitelists) {
            if (policy.getFrequencyLimit() == null) {
                continue;
            }
            long accesses = matcher.countAccesses(
                    sourceIp, destinationIp, effectivePort, at, policy.getFrequencyWindowSeconds());
            observed = observed == null ? accesses : Math.max(observed, accesses);
            if (accesses >= policy.getFrequencyLimit()) {
                return response(PolicyDecision.DENY, PolicyDecisionReason.FREQUENCY_EXCEEDED,
                        effectivePort, match, accesses, at, summaries);
            }
        }
        return response(PolicyDecision.ALLOW, PolicyDecisionReason.WHITELIST_MATCH,
                effectivePort, match, observed, at, summaries);
    }

    private PolicyEvaluationResponse response(
            PolicyDecision decision,
            PolicyDecisionReason reason,
            Integer effectivePort,
            PolicyMatch match,
            Long observedAccesses,
            Instant evaluatedAt,
            List<PolicyEvaluationResponse.MatchedPolicy> matched) {
        return new PolicyEvaluationResponse(decision, reason, effectivePort,
                match.sourceGroup(), match.destinationGroup(),
                observedAccesses == null ? null : observedAccesses.intValue(),
                evaluatedAt, matched);
    }

    private int effectivePort(PolicyEvaluationRequest request) {
        Integer servicePort = null;
        if (request.service() != null && !request.service().isBlank()) {
            servicePort = NetworkService.resolve(request.service())
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.BAD_REQUEST, "Unknown service name: " + request.service().trim()))
                    .port();
        }
        Integer port = request.destinationPort();
        if (port != null && servicePort != null && port.intValue() != servicePort.intValue()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "destinationPort and service do not refer to the same port");
        }
        if (port != null) {
            return port;
        }
        if (servicePort != null) {
            return servicePort;
        }
        throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "Either destinationPort or service must be provided");
    }

    private void ipLiteral(String value, String field) {
        if (matcher.address(value).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " must be an IP literal");
        }
    }
}