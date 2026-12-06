package com.payroll.portability.central;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Connection settings for the Central de Convênios. Timeouts are configured through
 * {@code spring.http.client.*}, which Spring Boot applies to the auto-configured RestClient.Builder.
 */
@Validated
@ConfigurationProperties(prefix = "central")
public record CentralProperties(@NotBlank String baseUrl) {
}
