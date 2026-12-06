package com.payroll.portability.common;

import com.payroll.portability.authorization.BeneficiaryNotAuthorizedException;
import com.payroll.portability.central.CentralIntegrationException;
import com.payroll.portability.central.CentralUnavailableException;
import com.payroll.portability.operation.IdempotencyKeyReuseException;
import com.payroll.portability.operation.InstallmentsNotEligibleException;
import com.payroll.portability.operation.OperationNotFoundException;
import com.payroll.portability.operation.OperationStatus;
import com.payroll.portability.operation.PortabilityOperation;
import com.payroll.portability.operation.PortabilitySubmissionException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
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

    @ExceptionHandler(IdempotencyKeyReuseException.class)
    public ProblemDetail handleIdempotencyKeyReuse(IdempotencyKeyReuseException ex) {
        return problem(HttpStatus.CONFLICT, "Idempotency key reused", ex.getMessage());
    }

    @ExceptionHandler(InstallmentsNotEligibleException.class)
    public ProblemDetail handleInstallmentsNotEligible(InstallmentsNotEligibleException ex) {
        ProblemDetail problem = problem(HttpStatus.CONFLICT, "Installments not eligible", ex.getMessage());
        problem.setProperty("installmentIds", ex.getInstallmentIds());
        return problem;
    }

    /**
     * The operation exists (FAILED or UNCERTAIN); its id and status are returned so the user sees what happened to it.
     */
    @ExceptionHandler(PortabilitySubmissionException.class)
    public ProblemDetail handlePortabilitySubmission(PortabilitySubmissionException ex) {
        PortabilityOperation operation = ex.getOperation();
        HttpStatus status = ex.getCause() instanceof CentralIntegrationException
                ? HttpStatus.BAD_GATEWAY
                : HttpStatus.SERVICE_UNAVAILABLE;
        String title = operation.getStatus() == OperationStatus.UNCERTAIN
                ? "Portability outcome uncertain"
                : "Portability not submitted";
        ProblemDetail problem = problem(status, title, operation.getFailureReason());
        problem.setProperty("operationId", operation.getId());
        problem.setProperty("operationStatus", operation.getStatus());
        return problem;
    }

    @ExceptionHandler(OperationNotFoundException.class)
    public ProblemDetail handleOperationNotFound(OperationNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "Operation not found", ex.getMessage());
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

    /**
     * Last resort: anything not handled above. The user gets the same error shape as every other failure,
     * without internal details; the stack trace stays in the log.
     */
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex) {
        log.error("Unexpected error", ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected error",
                "Something went wrong on our side. Please try again; if it persists, contact support.");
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

    /**
     * Raised when a controller validates other parameters besides the body (e.g. the Idempotency-Key header).
     */
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<String> errors = ex.getAllValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> error instanceof FieldError
                                ? error.getDefaultMessage()
                                : parameterName(result.getMethodParameter()) + " " + error.getDefaultMessage()))
                .toList();
        ProblemDetail body = problem(HttpStatus.BAD_REQUEST, "Invalid request", String.join("; ", errors));
        body.setProperty("errors", errors);
        return ResponseEntity.badRequest().body(body);
    }

    private static String parameterName(MethodParameter parameter) {
        RequestHeader header = parameter.getParameterAnnotation(RequestHeader.class);
        if (header != null && !header.value().isBlank()) {
            return header.value();
        }
        return parameter.getParameterName();
    }

    private static ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        return problem;
    }
}
