package com.payroll.portability.central.dto;

/**
 * Response of {@code POST /autorizacoes} (HTTP 201).
 */
public record CentralAuthorizationResponse(String autorizacaoId) {
}
