package com.payroll.portability.operation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.payroll.portability.authorization.AuthorizationService;
import com.payroll.portability.authorization.BeneficiaryAuthorization;
import com.payroll.portability.central.CentralClient;
import com.payroll.portability.central.CentralProperties;
import com.payroll.portability.common.GlobalExceptionHandler;
import com.payroll.portability.schedule.ScheduleService;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.web.client.RestClient;

/**
 * Integration of the real CentralClient, ScheduleService and PortabilityService against a local HTTP server that
 * behaves like mock-central.js. Only the database (repositories) is replaced, by a one-operation in-memory fake.
 * <p>
 * The simulator answers BEN_ERRO with an empty schedule and a 503 on the portability request (never both
 * reachable in one flow), so the two scenarios are covered separately.
 */
class CentralUnavailableIntegrationTest {

    /** Same status and body as mock-central.js gives a portability request of BEN_ERRO. */
    private static final String SIMULATOR_503 =
            "{\"erro\":\"Central indisponível no momento (simulado). Tente novamente.\"}";
    private static final String P001_AGENDA = """
            [{"parcelaId":"P001","convenioId":"CONV01","valor":150.00,"dataDesconto":"2026-01-10","status":"ABERTA"}]
            """;
    private static final DestinationAccount ACCOUNT = new DestinationAccount("001", "1234", "12345-6");

    private HttpServer stub;
    private final List<String> portabilityRequestBodies = new CopyOnWriteArrayList<>();
    private Map<String, String> agendas = Map.of();

    private PortabilityOperationRepository repository;
    private PortabilityOperation stored; // the single operation the fake repository holds
    private CentralClient centralClient;
    private PortabilityService portabilityService;
    private ScheduleService scheduleService;

    @BeforeEach
    void setUp() throws IOException {
        stub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stub.createContext("/", this::handle);
        stub.start();

        centralClient = spy(new CentralClient(RestClient.builder(),
                new CentralProperties("http://127.0.0.1:" + stub.getAddress().getPort())));

        AuthorizationService authorizationService = mock(AuthorizationService.class);
        when(authorizationService.requireAuthorization(anyString()))
                .thenAnswer(i -> BeneficiaryAuthorization.create(i.getArgument(0), "auth-1"));
        when(authorizationService.lockAuthorization(anyString()))
                .thenAnswer(i -> BeneficiaryAuthorization.create(i.getArgument(0), "auth-1"));

        repository = mock(PortabilityOperationRepository.class);
        when(repository.saveAndFlush(any())).thenAnswer(i -> stored = i.getArgument(0));
        when(repository.save(any())).thenAnswer(i -> stored = i.getArgument(0));
        when(repository.findByIdempotencyKey(anyString()))
                .thenAnswer(i -> Optional.ofNullable(stored).filter(o -> o.getIdempotencyKey().equals(i.getArgument(0))));
        when(repository.findInstallmentIds(anyString(), any())).thenAnswer(i -> {
            Collection<OperationStatus> statuses = i.getArgument(1);
            return stored != null && statuses.contains(stored.getStatus())
                    ? stored.getInstallments().stream().map(OperationInstallment::installmentId).toList()
                    : List.of();
        });

        scheduleService = new ScheduleService(authorizationService, centralClient, repository);
        portabilityService = new PortabilityService(repository, scheduleService, authorizationService, centralClient,
                TransactionOperations.withoutTransaction());
    }

    @AfterEach
    void tearDown() {
        stub.stop(0);
    }

    @Test
    void central503OnSubmissionFailsTheOperationReleasesInstallmentsAndIsNotRetried() {
        // The real BEN_ERRO has no installments to select, so this beneficiary has one: what matters is the 503.
        agendas = Map.of("BEN001", P001_AGENDA);
        var request = PortabilityRequest.of("BEN001", List.of("P001"), ACCOUNT);

        assertThatThrownBy(() -> portabilityService.requestPortability("key-1", request))
                .isInstanceOfSatisfying(PortabilitySubmissionException.class, ex -> {
                    assertThat(ex.getOperation().getStatus()).isEqualTo(OperationStatus.FAILED);
                    assertThat(ex.getOperation().getFailureReason())
                            .isEqualTo(PortabilityService.CENTRAL_UNAVAILABLE_REASON);
                    assertThat(ex.getOperation().getProtocol()).isNull();
                });
        assertThat(portabilityRequestBodies).containsExactly("{\"beneficiarioId\":\"BEN001\"}");

        // Nothing is confirmed, and the installment is available again for a new attempt.
        assertThat(stored.getStatus()).isNotIn(OperationStatus.CONFIRMED, OperationStatus.PENDING);
        assertThat(scheduleService.getSchedule("BEN001").installments())
                .singleElement()
                .matches(installment -> scheduleService.getSchedule("BEN001").isAvailable(installment));

        // Same key again: the stored FAILED operation is returned and the Central is not called again.
        var replay = portabilityService.requestPortability("key-1", request);
        assertThat(replay.created()).isFalse();
        assertThat(replay.operation().getStatus()).isEqualTo(OperationStatus.FAILED);
        assertThat(portabilityRequestBodies).hasSize(1);
    }

    @Test
    void benErroHasAnEmptyScheduleAndAnInventedInstallmentIsRejectedWith409WithoutCallingTheCentral()
            throws Exception {
        agendas = Map.of("BEN_ERRO", "[]"); // what the simulator really returns for BEN_ERRO
        MockMvc mockMvc = MockMvcBuilders
                .standaloneSetup(new PortabilityOperationController(portabilityService,
                        mock(OperationTrackingService.class)))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        assertThat(scheduleService.getSchedule("BEN_ERRO").installments()).isEmpty();

        mockMvc.perform(post("/api/portability-operations")
                        .header("Idempotency-Key", "key-erro")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"beneficiaryId":"BEN_ERRO","installmentIds":["P999"],
                                 "destinationAccount":{"bankCode":"001","branch":"1234","accountNumber":"12345-6"}}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.installmentIds[0]").value("P999"));

        verify(centralClient, never()).submitPortability(anyString());
        assertThat(portabilityRequestBodies).isEmpty();
        assertThat(stored).isNull(); // no operation was created
    }

    /** Minimal imitation of mock-central.js: the agenda per beneficiary, and 503 for every portability request. */
    private void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        int status = 404;
        String body = "{\"erro\":\"Rota não encontrada\"}";
        if ("GET".equals(exchange.getRequestMethod()) && path.matches("/beneficiarios/[^/]+/agenda")) {
            status = 200;
            body = agendas.getOrDefault(path.split("/")[2], "[]");
        } else if ("POST".equals(exchange.getRequestMethod()) && path.equals("/operacoes-portabilidade")) {
            portabilityRequestBodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            status = 503;
            body = SIMULATOR_503;
        }
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
