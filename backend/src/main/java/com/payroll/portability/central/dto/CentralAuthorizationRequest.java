package com.payroll.portability.central.dto;

/**
 * Body of {@code POST /autorizacoes}, using the Central's field names.
 */
public record CentralAuthorizationRequest(String beneficiarioId) {
}
