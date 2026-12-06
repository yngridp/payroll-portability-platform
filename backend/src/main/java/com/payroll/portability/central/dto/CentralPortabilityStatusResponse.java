package com.payroll.portability.central.dto;

/** Body of {@code GET /operacoes-portabilidade/{protocolo}} once the Central has decided. */
public record CentralPortabilityStatusResponse(String status, String motivoRejeicao) {
}
