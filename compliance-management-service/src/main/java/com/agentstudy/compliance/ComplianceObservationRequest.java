package com.agentstudy.compliance;

import com.agentstudy.compliance.finding.FindingStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public record ComplianceObservationRequest(
        @NotNull @Valid ComplianceAlertRequest alert,
        @NotNull FindingStatus status) {
}
