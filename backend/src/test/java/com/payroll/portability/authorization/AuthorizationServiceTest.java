package com.payroll.portability.authorization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.payroll.portability.central.CentralClient;
import com.payroll.portability.central.CentralUnavailableException;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class AuthorizationServiceTest {

    @Mock
    private BeneficiaryAuthorizationRepository repository;

    @Mock
    private CentralClient centralClient;

    @InjectMocks
    private AuthorizationService service;

    @Test
    void registersNewAuthorizationAtCentralAndPersistsIt() {
        when(repository.findByBeneficiaryId("BEN001")).thenReturn(Optional.empty());
        when(centralClient.createAuthorization("BEN001")).thenReturn("auth-123");
        when(repository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var result = service.authorize(" ben001 ");

        assertThat(result.created()).isTrue();
        assertThat(result.authorization().getBeneficiaryId()).isEqualTo("BEN001");
        assertThat(result.authorization().getCentralAuthorizationId()).isEqualTo("auth-123");
    }

    @Test
    void returnsExistingAuthorizationWithoutCallingCentral() {
        var existing = BeneficiaryAuthorization.create("BEN001", "auth-123");
        when(repository.findByBeneficiaryId("BEN001")).thenReturn(Optional.of(existing));

        var result = service.authorize("BEN001");

        assertThat(result.created()).isFalse();
        assertThat(result.authorization()).isSameAs(existing);
        verifyNoInteractions(centralClient);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void getAuthorizationReturnsTheStoredOneWithoutCallingCentralOrWriting() {
        var existing = BeneficiaryAuthorization.create("BEN001", "auth-123");
        when(repository.findByBeneficiaryId("BEN001")).thenReturn(Optional.of(existing));

        assertThat(service.getAuthorization("  ben001 ")).isSameAs(existing);

        verifyNoInteractions(centralClient);
        verify(repository, never()).saveAndFlush(any());
        verify(repository, never()).save(any());
    }

    @Test
    void getAuthorizationFailsWhenThereIsNoAuthorizationAndNeverRegistersOne() {
        when(repository.findByBeneficiaryId("BEN009")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getAuthorization("BEN009"))
                .isInstanceOf(BeneficiaryNotAuthorizedException.class);

        verifyNoInteractions(centralClient);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void doesNotPersistWhenCentralIsUnavailable() {
        when(repository.findByBeneficiaryId("BEN001")).thenReturn(Optional.empty());
        when(centralClient.createAuthorization("BEN001"))
                .thenThrow(new CentralUnavailableException("down", null));

        assertThatThrownBy(() -> service.authorize("BEN001"))
                .isInstanceOf(CentralUnavailableException.class);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void returnsAuthorizationStoredByConcurrentRequest() {
        var concurrent = BeneficiaryAuthorization.create("BEN001", "auth-first");
        when(repository.findByBeneficiaryId("BEN001"))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(concurrent));
        when(centralClient.createAuthorization("BEN001")).thenReturn("auth-second");
        when(repository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("duplicate"));

        var result = service.authorize("BEN001");

        assertThat(result.created()).isFalse();
        assertThat(result.authorization()).isSameAs(concurrent);
    }
}
