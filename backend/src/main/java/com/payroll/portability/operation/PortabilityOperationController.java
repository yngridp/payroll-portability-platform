package com.payroll.portability.operation;

import com.payroll.portability.operation.dto.CreatePortabilityRequest;
import com.payroll.portability.operation.dto.OperationResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/portability-operations")
public class PortabilityOperationController {

    static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    private final PortabilityService portabilityService;
    private final OperationTrackingService trackingService;

    public PortabilityOperationController(PortabilityService portabilityService,
                                          OperationTrackingService trackingService) {
        this.portabilityService = portabilityService;
        this.trackingService = trackingService;
    }

    /** Returns the operation; while it is PENDING the status is refreshed from the Central first. */
    @GetMapping("/{id}")
    public OperationResponse getOperation(@PathVariable UUID id) {
        return OperationResponse.from(trackingService.getOperation(id));
    }

    /**
     * Returns 202 when the operation is created and accepted by the Central, or 200 when the same
     * request (same Idempotency-Key and data) was already received.
     */
    @PostMapping
    public ResponseEntity<OperationResponse> requestPortability(
            @RequestHeader(IDEMPOTENCY_KEY_HEADER) @NotBlank @Size(max = 100) String idempotencyKey,
            @Valid @RequestBody CreatePortabilityRequest request) {
        var result = portabilityService.requestPortability(idempotencyKey.trim(), request.toDomain());
        HttpStatus status = result.created() ? HttpStatus.ACCEPTED : HttpStatus.OK;
        return ResponseEntity.status(status).body(OperationResponse.from(result.operation()));
    }
}
