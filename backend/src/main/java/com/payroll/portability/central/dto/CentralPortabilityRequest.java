package com.payroll.portability.central.dto;

/**
 * Body of {@code POST /operacoes-portabilidade}. The Central contract only uses the beneficiary id:
 * installments and destination account are validated and stored by this platform, not sent.
 */
public record CentralPortabilityRequest(String beneficiarioId) {
}
