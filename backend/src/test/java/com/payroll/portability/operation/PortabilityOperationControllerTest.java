package com.payroll.portability.operation;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.payroll.portability.central.CentralIntegrationException;
import com.payroll.portability.central.CentralUnavailableException;
import com.payroll.portability.operation.PortabilityService.SubmissionResult;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@WebMvcTest(PortabilityOperationController.class)
class PortabilityOperationControllerTest {

    private static final String VALID_BODY = """
            {"beneficiaryId":"BEN001","installmentIds":["P001"],
             "destinationAccount":{"bankCode":"001","branch":"1234","accountNumber":"12345-6"}}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PortabilityService portabilityService;

    @MockitoBean
    private OperationTrackingService trackingService;

    @Test
    void getReturnsTheTrackedOperation() throws Exception {
        PortabilityOperation operation = operation();
        operation.markPending("proto-1");
        operation.markConfirmed();
        when(trackingService.getOperation(operation.getId())).thenReturn(operation);

        mockMvc.perform(get("/api/portability-operations/" + operation.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.protocol").value("proto-1"));
    }

    @Test
    void listReturnsTheBeneficiaryOperationsNewestFirst() throws Exception {
        PortabilityOperation uncertain = operation();
        uncertain.markUncertain(PortabilityService.CENTRAL_NO_ANSWER_REASON);
        PortabilityOperation pending = operation();
        pending.markPending("proto-1");
        when(trackingService.listByBeneficiary("BEN001")).thenReturn(List.of(uncertain, pending));

        mockMvc.perform(get("/api/portability-operations").param("beneficiaryId", "BEN001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].status").value("UNCERTAIN"))
                .andExpect(jsonPath("$[1].status").value("PENDING"))
                .andExpect(jsonPath("$[1].protocol").value("proto-1"));
    }

    @Test
    void listReturnsAnEmptyArrayWhenThereAreNoOperations() throws Exception {
        when(trackingService.listByBeneficiary("BEN009")).thenReturn(List.of());

        mockMvc.perform(get("/api/portability-operations").param("beneficiaryId", "BEN009"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void listRequiresAValidBeneficiaryId() throws Exception {
        mockMvc.perform(get("/api/portability-operations")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/portability-operations").param("beneficiaryId", "bad id!"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(trackingService);
    }

    @Test
    void getReturns404WhenOperationDoesNotExist() throws Exception {
        UUID id = UUID.randomUUID();
        when(trackingService.getOperation(id)).thenThrow(new OperationNotFoundException(id));

        mockMvc.perform(get("/api/portability-operations/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void unexpectedErrorsAreReturnedAsProblemDetailWithoutInternalDetails() throws Exception {
        UUID id = UUID.randomUUID();
        when(trackingService.getOperation(id)).thenThrow(new IllegalStateException("secret internal detail"));

        mockMvc.perform(get("/api/portability-operations/" + id))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.title").value("Unexpected error"))
                .andExpect(jsonPath("$.detail", not(containsString("secret"))));
    }

    @Test
    void getReturns400WhenIdIsNotAUuid() throws Exception {
        mockMvc.perform(get("/api/portability-operations/not-a-uuid")).andExpect(status().isBadRequest());
    }

    @Test
    void returns202WhenOperationIsCreated() throws Exception {
        PortabilityOperation operation = operation();
        operation.markPending("proto-1");
        when(portabilityService.requestPortability(eq("key-1"), any()))
                .thenReturn(new SubmissionResult(operation, true));

        mockMvc.perform(request("key-1", VALID_BODY))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.protocol").value("proto-1"))
                .andExpect(jsonPath("$.totalAmount").value(150.00))
                .andExpect(jsonPath("$.installments[0].installmentId").value("P001"))
                .andExpect(jsonPath("$.destinationAccount.bankCode").value("001"));
    }

    @Test
    void returns200WhenRequestIsReplayed() throws Exception {
        when(portabilityService.requestPortability(eq("key-1"), any()))
                .thenReturn(new SubmissionResult(operation(), false));

        mockMvc.perform(request("key-1", VALID_BODY)).andExpect(status().isOk());
    }

    @Test
    void returns400WhenIdempotencyKeyIsMissing() throws Exception {
        mockMvc.perform(post("/api/portability-operations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(portabilityService);
    }

    @Test
    void returns400WhenIdempotencyKeyIsTooLong() throws Exception {
        mockMvc.perform(request("k".repeat(101), VALID_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0]").value(startsWith("Idempotency-Key")));
        verifyNoInteractions(portabilityService);
    }

    @Test
    void returns400WhenBodyIsInvalid() throws Exception {
        String body = """
                {"beneficiaryId":"BEN001","installmentIds":[],
                 "destinationAccount":{"bankCode":"1","branch":"1234","accountNumber":"abc"}}
                """;

        mockMvc.perform(request("key-1", body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.length()").value(3));
        verifyNoInteractions(portabilityService);
    }

    @Test
    void returns409WhenKeyIsReusedWithDifferentData() throws Exception {
        when(portabilityService.requestPortability(eq("key-1"), any())).thenThrow(new IdempotencyKeyReuseException());

        mockMvc.perform(request("key-1", VALID_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Idempotency key reused"));
    }

    @Test
    void returns409WhenInstallmentsAreNotEligible() throws Exception {
        when(portabilityService.requestPortability(eq("key-1"), any()))
                .thenThrow(new InstallmentsNotEligibleException(List.of("P001")));

        mockMvc.perform(request("key-1", VALID_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.installmentIds[0]").value("P001"));
    }

    @Test
    void returns503WithFailedOperationWhenCentralIsUnavailable() throws Exception {
        PortabilityOperation operation = operation();
        operation.markFailed(PortabilityService.CENTRAL_UNAVAILABLE_REASON);
        when(portabilityService.requestPortability(eq("key-1"), any())).thenThrow(new PortabilitySubmissionException(
                operation, new CentralUnavailableException("503", null)));

        mockMvc.perform(request("key-1", VALID_BODY))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.operationId").value(operation.getId().toString()))
                .andExpect(jsonPath("$.operationStatus").value("FAILED"))
                .andExpect(jsonPath("$.detail").value(PortabilityService.CENTRAL_UNAVAILABLE_REASON));
    }

    @Test
    void returns502WhenCentralAnswersUnexpectedly() throws Exception {
        PortabilityOperation operation = operation();
        operation.markUncertain(PortabilityService.CENTRAL_UNEXPECTED_REASON);
        when(portabilityService.requestPortability(eq("key-1"), any())).thenThrow(new PortabilitySubmissionException(
                operation, new CentralIntegrationException("no protocol")));

        mockMvc.perform(request("key-1", VALID_BODY))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.operationStatus").value("UNCERTAIN"));
    }

    @Test
    void returns503WithUncertainOperationWhenCentralTimesOut() throws Exception {
        PortabilityOperation operation = operation();
        operation.markUncertain(PortabilityService.CENTRAL_NO_ANSWER_REASON);
        when(portabilityService.requestPortability(eq("key-1"), any())).thenThrow(new PortabilitySubmissionException(
                operation, new CentralUnavailableException("timeout", null, true)));

        mockMvc.perform(request("key-1", VALID_BODY))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.title").value("Portability outcome uncertain"))
                .andExpect(jsonPath("$.operationStatus").value("UNCERTAIN"));
    }

    private static MockHttpServletRequestBuilder request(String idempotencyKey, String body) {
        return post("/api/portability-operations")
                .header("Idempotency-Key", idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private static PortabilityOperation operation() {
        return PortabilityOperation.request("key-1", "fingerprint", "BEN001",
                new DestinationAccount("001", "1234", "12345-6"),
                List.of(new OperationInstallment("P001", "CONV01", new BigDecimal("150.00"), LocalDate.of(2026, 1, 10))));
    }
}
