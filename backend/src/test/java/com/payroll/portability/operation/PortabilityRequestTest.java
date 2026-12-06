package com.payroll.portability.operation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class PortabilityRequestTest {

    private static final DestinationAccount ACCOUNT = new DestinationAccount("001", "1234", "12345-6");

    @Test
    void sameIntentProducesSameFingerprintRegardlessOfFormatting() {
        var first = PortabilityRequest.of("BEN001", List.of("P001", "P002"), ACCOUNT);
        var second = PortabilityRequest.of(" ben001 ", List.of("P002", " P001", "P002"),
                new DestinationAccount(" 001", "1234 ", " 12345-6 "));

        assertThat(second.installmentIds()).containsExactly("P001", "P002");
        assertThat(second.fingerprint()).isEqualTo(first.fingerprint());
    }

    @Test
    void differentDataProducesDifferentFingerprint() {
        var base = PortabilityRequest.of("BEN001", List.of("P001"), ACCOUNT);

        assertThat(PortabilityRequest.of("BEN001", List.of("P001", "P002"), ACCOUNT).fingerprint())
                .isNotEqualTo(base.fingerprint());
        assertThat(PortabilityRequest.of("BEN001", List.of("P001"),
                new DestinationAccount("001", "1234", "99999-9")).fingerprint())
                .isNotEqualTo(base.fingerprint());
        assertThat(PortabilityRequest.of("BEN002", List.of("P001"), ACCOUNT).fingerprint())
                .isNotEqualTo(base.fingerprint());
    }
}
