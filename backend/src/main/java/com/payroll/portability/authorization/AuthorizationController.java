package com.payroll.portability.authorization;

import com.payroll.portability.authorization.dto.AuthorizationResponse;
import com.payroll.portability.authorization.dto.CreateAuthorizationRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/authorizations")
public class AuthorizationController {

    private final AuthorizationService authorizationService;

    public AuthorizationController(AuthorizationService authorizationService) {
        this.authorizationService = authorizationService;
    }

    /**
     * Returns 201 when the opt-in is registered now, or 200 when the beneficiary was already authorized.
     */
    @PostMapping
    public ResponseEntity<AuthorizationResponse> authorize(@Valid @RequestBody CreateAuthorizationRequest request) {
        var result = authorizationService.authorize(request.beneficiaryId());
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(AuthorizationResponse.from(result.authorization()));
    }
}
