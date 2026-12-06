package com.payroll.portability.central;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import java.io.IOException;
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
    void responseWithoutIdIsAnIntegrationError() {
        server.expect(requestTo(BASE_URL + "/autorizacoes"))
                .andRespond(withStatus(HttpStatus.CREATED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{}"));

        assertThatThrownBy(() -> centralClient.createAuthorization("BEN001"))
                .isInstanceOf(CentralIntegrationException.class);
    }
}
