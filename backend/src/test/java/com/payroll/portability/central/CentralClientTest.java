package com.payroll.portability.central;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import com.payroll.portability.central.dto.CentralInstallment;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.client.RestClientTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.client.MockRestServiceServer;

/**
 * Verifies the HTTP contract with the Central de Convênios simulator (mock-central.js).
 */
@RestClientTest(CentralClient.class)
@EnableConfigurationProperties(CentralProperties.class)
class CentralClientTest {

    private static final String BASE_URL = "http://central.test";

    @Autowired
    private CentralClient centralClient;

    @Autowired
    private MockRestServiceServer server;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("central.base-url", () -> BASE_URL);
    }

    @Test
    void createAuthorizationSendsBeneficiaryIdAndReturnsCentralId() {
        server.expect(requestTo(BASE_URL + "/autorizacoes"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("{\"beneficiarioId\":\"BEN001\"}", true))
                .andRespond(withStatus(HttpStatus.CREATED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"autorizacaoId\":\"auth-123\"}"));

        String authorizationId = centralClient.createAuthorization("BEN001");

        assertThat(authorizationId).isEqualTo("auth-123");
        server.verify();
    }

    @Test
    void serverErrorIsTranslatedToCentralUnavailable() {
        server.expect(requestTo(BASE_URL + "/autorizacoes"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"erro\":\"Central indisponível\"}"));

        assertThatThrownBy(() -> centralClient.createAuthorization("BEN001"))
                .isInstanceOf(CentralUnavailableException.class);
    }

    @Test
    void connectionFailureIsTranslatedToCentralUnavailable() {
        server.expect(requestTo(BASE_URL + "/autorizacoes"))
                .andRespond(withException(new IOException("Connection refused")));

        assertThatThrownBy(() -> centralClient.createAuthorization("BEN001"))
                .isInstanceOf(CentralUnavailableException.class);
    }

    @Test
    void getScheduleParsesCentralInstallments() {
        server.expect(requestTo(BASE_URL + "/beneficiarios/BEN001/agenda"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.OK)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("""
                                [{"parcelaId":"P001","convenioId":"CONV01","valor":150,"dataDesconto":"2026-01-10","status":"ABERTA"}]
                                """));

        List<CentralInstallment> schedule = centralClient.getSchedule("BEN001");

        assertThat(schedule).containsExactly(new CentralInstallment(
                "P001", "CONV01", new BigDecimal("150"), LocalDate.of(2026, 1, 10), "ABERTA"));
    }

    @Test
    void getScheduleKeepsExactMonetaryValues() {
        server.expect(requestTo(BASE_URL + "/beneficiarios/BEN001/agenda"))
                .andRespond(withStatus(HttpStatus.OK)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("""
                                [{"parcelaId":"P001","convenioId":"CONV01","valor":1234.57,"dataDesconto":"2026-01-10","status":"ABERTA"},
                                 {"parcelaId":"P002","convenioId":"CONV01","valor":0.10,"dataDesconto":"2026-02-10","status":"ABERTA"}]
                                """));

        List<CentralInstallment> schedule = centralClient.getSchedule("BEN001");

        // BigDecimal keeps the exact decimal value (a double would turn 0.10 into 0.1000000000000000055...)
        assertThat(schedule.get(0).valor()).isEqualByComparingTo("1234.57");
        assertThat(schedule.get(1).valor().add(new BigDecimal("0.20"))).isEqualByComparingTo("0.30");
    }

    @Test
    void malformedScheduleIsAnIntegrationError() {
        server.expect(requestTo(BASE_URL + "/beneficiarios/BEN001/agenda"))
                .andRespond(withStatus(HttpStatus.OK)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"unexpected\":true}"));

        assertThatThrownBy(() -> centralClient.getSchedule("BEN001"))
                .isInstanceOf(CentralIntegrationException.class);
    }

    @Test
    void unexpectedClientErrorIsAnIntegrationError() {
        server.expect(requestTo(BASE_URL + "/beneficiarios/BEN001/agenda"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"erro\":\"Rota não encontrada\"}"));

        assertThatThrownBy(() -> centralClient.getSchedule("BEN001"))
                .isInstanceOf(CentralIntegrationException.class);
    }

    @Test
    void timeoutIsTranslatedToCentralUnavailable() {
        server.expect(requestTo(BASE_URL + "/beneficiarios/BEN001/agenda"))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));

        assertThatThrownBy(() -> centralClient.getSchedule("BEN001"))
                .isInstanceOf(CentralUnavailableException.class);
    }

    @Test
    void submitPortabilitySendsOnlyBeneficiaryIdAndReturnsProtocol() {
        server.expect(requestTo(BASE_URL + "/operacoes-portabilidade"))
                .andExpect(method(HttpMethod.POST))
                // strict comparison: any extra field (installments, account) would fail the test
                .andExpect(content().json("{\"beneficiarioId\":\"BEN001\"}", true))
                .andRespond(withStatus(HttpStatus.ACCEPTED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"protocolo\":\"proto-123\"}"));

        assertThat(centralClient.submitPortability("BEN001")).isEqualTo("proto-123");
        server.verify();
    }

    @Test
    void submitPortabilityServiceUnavailableIsNotATimeout() {
        server.expect(requestTo(BASE_URL + "/operacoes-portabilidade"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"erro\":\"Central indisponível no momento (simulado). Tente novamente.\"}"));

        assertThatThrownBy(() -> centralClient.submitPortability("BEN_ERRO"))
                .isInstanceOfSatisfying(CentralUnavailableException.class,
                        ex -> assertThat(ex.isOutcomeUncertain()).isFalse());
    }

    @Test
    void submitPortabilityTimeoutIsFlaggedAsUncertain() {
        server.expect(requestTo(BASE_URL + "/operacoes-portabilidade"))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));

        assertThatThrownBy(() -> centralClient.submitPortability("BEN001"))
                .isInstanceOfSatisfying(CentralUnavailableException.class,
                        ex -> assertThat(ex.isOutcomeUncertain()).isTrue());
    }

    @Test
    void submitPortabilityConnectionRefusedIsProvenNotProcessed() {
        server.expect(requestTo(BASE_URL + "/operacoes-portabilidade"))
                .andRespond(withException(new ConnectException("Connection refused")));

        assertThatThrownBy(() -> centralClient.submitPortability("BEN001"))
                .isInstanceOfSatisfying(CentralUnavailableException.class,
                        ex -> assertThat(ex.isOutcomeUncertain()).isFalse());
    }

    @Test
    void submitPortabilityConnectionLostMidRequestIsUncertain() {
        server.expect(requestTo(BASE_URL + "/operacoes-portabilidade"))
                .andRespond(withException(new IOException("Connection reset")));

        assertThatThrownBy(() -> centralClient.submitPortability("BEN001"))
                .isInstanceOfSatisfying(CentralUnavailableException.class,
                        ex -> assertThat(ex.isOutcomeUncertain()).isTrue());
    }

    @Test
    void submitPortabilityUnexpectedServerErrorIsUncertain() {
        server.expect(requestTo(BASE_URL + "/operacoes-portabilidade"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThatThrownBy(() -> centralClient.submitPortability("BEN001"))
                .isInstanceOfSatisfying(CentralUnavailableException.class,
                        ex -> assertThat(ex.isOutcomeUncertain()).isTrue());
    }

    @Test
    void statusIsPendingWhileTheCentralAnswersNoContent() {
        server.expect(requestTo(BASE_URL + "/operacoes-portabilidade/proto-1"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NO_CONTENT).header("Retry-After", "2"));

        assertThat(centralClient.getPortabilityStatus("proto-1").outcome())
                .isEqualTo(PortabilityStatusResult.Outcome.PENDING);
    }

    @Test
    void statusConfirmed() {
        server.expect(requestTo(BASE_URL + "/operacoes-portabilidade/proto-1"))
                .andRespond(withStatus(HttpStatus.OK).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"status\":\"CONFIRMADA\",\"motivoRejeicao\":null}"));

        assertThat(centralClient.getPortabilityStatus("proto-1").outcome())
                .isEqualTo(PortabilityStatusResult.Outcome.CONFIRMED);
    }

    @Test
    void statusRejectedCarriesTheReason() {
        server.expect(requestTo(BASE_URL + "/operacoes-portabilidade/proto-1"))
                .andRespond(withStatus(HttpStatus.OK).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"status\":\"REJEITADA\",\"motivoRejeicao\":\"Beneficiário atingiu o limite de margem consignável\"}"));

        PortabilityStatusResult result = centralClient.getPortabilityStatus("proto-1");

        assertThat(result.outcome()).isEqualTo(PortabilityStatusResult.Outcome.REJECTED);
        assertThat(result.rejectionReason()).isEqualTo("Beneficiário atingiu o limite de margem consignável");
    }

    @Test
    void statusUnknownProtocolIsNotAnError() {
        server.expect(requestTo(BASE_URL + "/operacoes-portabilidade/proto-1"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"erro\":\"Protocolo não encontrado\"}"));

        assertThat(centralClient.getPortabilityStatus("proto-1").outcome())
                .isEqualTo(PortabilityStatusResult.Outcome.UNKNOWN_PROTOCOL);
    }

    @Test
    void statusWithUnexpectedValueIsAnIntegrationError() {
        server.expect(requestTo(BASE_URL + "/operacoes-portabilidade/proto-1"))
                .andRespond(withStatus(HttpStatus.OK).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"status\":\"SOMETHING_NEW\"}"));

        assertThatThrownBy(() -> centralClient.getPortabilityStatus("proto-1"))
                .isInstanceOf(CentralIntegrationException.class);
    }

    @Test
    void statusWhenCentralIsDownIsUnavailable() {
        server.expect(requestTo(BASE_URL + "/operacoes-portabilidade/proto-1"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> centralClient.getPortabilityStatus("proto-1"))
                .isInstanceOf(CentralUnavailableException.class);
    }

    @Test
    void getScheduleReturnsEmptyListForUnknownBeneficiary() {
        server.expect(requestTo(BASE_URL + "/beneficiarios/UNKNOWN/agenda"))
                .andRespond(withStatus(HttpStatus.OK).contentType(MediaType.APPLICATION_JSON).body("[]"));

        assertThat(centralClient.getSchedule("UNKNOWN")).isEmpty();
    }

    @Test
    void responseWithoutIdIsAnIntegrationError() {
        server.expect(requestTo(BASE_URL + "/autorizacoes"))
                .andRespond(withStatus(HttpStatus.CREATED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{}"));

        assertThatThrownBy(() -> centralClient.createAuthorization("BEN001"))
                .isInstanceOf(CentralIntegrationException.class);
    }
}
