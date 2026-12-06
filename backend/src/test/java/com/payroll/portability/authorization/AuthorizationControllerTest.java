package com.payroll.portability.authorization;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.payroll.portability.authorization.AuthorizationService.AuthorizationResult;
import com.payroll.portability.central.CentralUnavailableException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AuthorizationController.class)
class AuthorizationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthorizationService authorizationService;

    @Test
    void returns201WhenAuthorizationIsCreated() throws Exception {
        var authorization = BeneficiaryAuthorization.create("BEN001", "auth-123");
        when(authorizationService.authorize("BEN001")).thenReturn(new AuthorizationResult(authorization, true));

        mockMvc.perform(post("/api/authorizations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"beneficiaryId\":\"BEN001\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.beneficiaryId").value("BEN001"))
                .andExpect(jsonPath("$.centralAuthorizationId").value("auth-123"));
    }

    @Test
    void returns200WhenBeneficiaryWasAlreadyAuthorized() throws Exception {
        var authorization = BeneficiaryAuthorization.create("BEN001", "auth-123");
        when(authorizationService.authorize("BEN001")).thenReturn(new AuthorizationResult(authorization, false));

        mockMvc.perform(post("/api/authorizations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"beneficiaryId\":\"BEN001\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void getReturnsTheExistingAuthorization() throws Exception {
        when(authorizationService.getAuthorization("BEN001"))
                .thenReturn(BeneficiaryAuthorization.create("BEN001", "auth-123"));

        mockMvc.perform(get("/api/authorizations/BEN001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.beneficiaryId").value("BEN001"))
                .andExpect(jsonPath("$.centralAuthorizationId").value("auth-123"));
    }

    @Test
    void getReturns422WhenBeneficiaryHasNotAuthorizedYet() throws Exception {
        when(authorizationService.getAuthorization("BEN009")).thenThrow(new BeneficiaryNotAuthorizedException("BEN009"));

        mockMvc.perform(get("/api/authorizations/BEN009"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.title").value("Beneficiary not authorized"));
    }

    @Test
    void returns400WhenBeneficiaryIdIsBlank() throws Exception {
        mockMvc.perform(post("/api/authorizations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"beneficiaryId\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid request"));
    }

    @Test
    void returns503WhenCentralIsUnavailable() throws Exception {
        when(authorizationService.authorize("BEN001")).thenThrow(new CentralUnavailableException("down", null));

        mockMvc.perform(post("/api/authorizations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"beneficiaryId\":\"BEN001\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.title").value("Central unavailable"));
    }
}
