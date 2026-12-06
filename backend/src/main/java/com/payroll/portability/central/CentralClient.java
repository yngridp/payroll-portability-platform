package com.payroll.portability.central;

import com.payroll.portability.central.dto.CentralAuthorizationRequest;
import com.payroll.portability.central.dto.CentralAuthorizationResponse;
import com.payroll.portability.central.dto.CentralInstallment;
import com.payroll.portability.central.dto.CentralPortabilityRequest;
import com.payroll.portability.central.dto.CentralPortabilityResponse;
import java.net.ConnectException;
import java.net.UnknownHostException;
import java.net.http.HttpConnectTimeoutException;
import java.util.List;
import java.util.function.Supplier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * HTTP client for the Central de Convênios simulator.
 * <p>
 * This is the only place that knows the Central's contract (Portuguese field names and paths);
 * the rest of the application works with domain types in English.
 */
@Component
public class CentralClient {

    private final RestClient restClient;

    public CentralClient(RestClient.Builder restClientBuilder, CentralProperties properties) {
        this.restClient = restClientBuilder.baseUrl(properties.baseUrl()).build();
    }

    /**
     * Registers the beneficiary opt-in at the Central and returns the authorization id it generated.
     */
    public String createAuthorization(String beneficiaryId) {
        CentralAuthorizationResponse response = execute(() -> restClient.post()
                .uri("/autorizacoes")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new CentralAuthorizationRequest(beneficiaryId))
                .retrieve()
                .body(CentralAuthorizationResponse.class));

        if (response == null || response.autorizacaoId() == null || response.autorizacaoId().isBlank()) {
            throw new CentralIntegrationException("Central returned an authorization without an id");
        }
        return response.autorizacaoId();
    }

    /**
     * Returns the future discount schedule of a beneficiary. The Central answers an empty list
     * for unknown beneficiaries.
     */
    public List<CentralInstallment> getSchedule(String beneficiaryId) {
        CentralInstallment[] installments = execute(() -> restClient.get()
                .uri("/beneficiarios/{beneficiaryId}/agenda", beneficiaryId)
                .retrieve()
                .body(CentralInstallment[].class));

        return installments == null ? List.of() : List.of(installments);
    }

    /**
     * Submits a portability request and returns the protocol used to follow its status.
     * Only the beneficiary id is sent, exactly as the Central contract defines.
     */
    public String submitPortability(String beneficiaryId) {
        CentralPortabilityResponse response = execute(() -> restClient.post()
                .uri("/operacoes-portabilidade")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new CentralPortabilityRequest(beneficiaryId))
                .retrieve()
                .body(CentralPortabilityResponse.class));

        if (response == null || response.protocolo() == null || response.protocolo().isBlank()) {
            throw new CentralIntegrationException("Central accepted the portability without a protocol");
        }
        return response.protocolo();
    }

    /**
     * Translates transport and HTTP errors into the two failure types the application handles.
     */
    private <T> T execute(Supplier<T> call) {
        try {
            return call.get();
        } catch (ResourceAccessException ex) {
            // Only a connection that was never established proves the Central saw nothing.
            throw new CentralUnavailableException("Central de Convênios is unavailable", ex, !neverConnected(ex));
        } catch (HttpServerErrorException ex) {
            // 503 is the Central explicitly saying "not processed"; any other 5xx leaves the outcome open.
            boolean explicitRefusal = ex.getStatusCode().value() == 503;
            throw new CentralUnavailableException("Central de Convênios is unavailable", ex, !explicitRefusal);
        } catch (HttpClientErrorException ex) {
            throw new CentralIntegrationException(
                    "Central de Convênios rejected the request with status " + ex.getStatusCode().value(), ex);
        } catch (RestClientException ex) {
            throw new CentralIntegrationException("Unexpected response from Central de Convênios", ex);
        }
    }

    /** True when the failure happened while connecting, before any byte of the request was sent. */
    private static boolean neverConnected(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConnectException || cause instanceof UnknownHostException
                    || cause instanceof HttpConnectTimeoutException) {
                return true;
            }
        }
        return false;
    }
}
