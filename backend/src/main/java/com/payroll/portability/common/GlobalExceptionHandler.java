package com.payroll.portability.common;

import com.payroll.portability.authorization.BeneficiaryNotAuthorizedException;
import com.payroll.portability.central.CentralIntegrationException;
import com.payroll.portability.central.CentralUnavailableException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Converts exceptions into RFC 7807 {@link ProblemDetail} responses, so the frontend always
 * receives the same error shape: {@code { title, status, detail }}.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BeneficiaryNotAuthorizedException.class)
    public ProblemDetail handleNotAuthorized(BeneficiaryNotAuthorizedException ex) {
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, "Beneficiary not authorized", ex.getMessage());
    }

    @ExceptionHandler(CentralUnavailableException.class)
    public ProblemDetail handleCentralUnavailable(CentralUnavailableException ex) {
        log.warn("Central de Convênios unavailable: {}", ex.getCause() != null ? ex.getCause().getMessage() : ex.getMessage());
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "Central unavailable",
                "The Central de Convênios is unavailable at the moment. Please try again in a few moments.");
    }

    @ExceptionHandler(CentralIntegrationException.class)
    public ProblemDetail handleCentralIntegration(CentralIntegrationException ex) {
        log.error("Unexpected response from Central de Convênios", ex);
        return problem(HttpStatus.BAD_GATEWAY, "Central integration error",
                "The Central de Convênios returned an unexpected response.");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<String> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getDefaultMessage())
                .toList();
        ProblemDetail body = problem(HttpStatus.BAD_REQUEST, "Invalid request", String.join("; ", errors));
        body.setProperty("errors", errors);
        return ResponseEntity.badRequest().body(body);
    }

    private static ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        return problem;
    }
}
