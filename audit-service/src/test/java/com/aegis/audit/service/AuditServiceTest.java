package com.aegis.audit.service;

import com.aegis.audit.dto.AuditLogDto;
import com.aegis.audit.dto.AuditPageResponse;
import com.aegis.audit.dto.CreateAuditLogRequest;
import com.aegis.audit.entity.AuditLog;
import com.aegis.audit.repository.AuditLogRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditServiceTest {

    @Mock
    private AuditLogRepository auditLogRepository;

    @InjectMocks
    private AuditService auditService;

    @Captor
    private ArgumentCaptor<AuditLog> auditLogCaptor;

    @Captor
    private ArgumentCaptor<Pageable> pageableCaptor;

    @Test
    void recordEventShouldNormalizeFieldsAndSetUtcTimestamp() {
        CreateAuditLogRequest request = new CreateAuditLogRequest(
                1L, "cmd@aegis.mil", " commander ", " mission_intercept ",
                " mission ", "MSN-01", AuditLog.AuditOutcome.SUCCESS, "OK", "10.0.0.1");

        when(auditLogRepository.save(any(AuditLog.class))).thenAnswer(inv -> {
            AuditLog log = inv.getArgument(0);
            log.setId(42L);
            return log;
        });

        AuditLogDto result = auditService.recordEvent(request);

        verify(auditLogRepository).save(auditLogCaptor.capture());
        AuditLog persisted = auditLogCaptor.getValue();
        assertThat(persisted.getUserRole()).isEqualTo("COMMANDER");
        assertThat(persisted.getAction()).isEqualTo("MISSION_INTERCEPT");
        assertThat(persisted.getResourceType()).isEqualTo("MISSION");
        assertThat(persisted.getTimestamp()).isNotNull();

        assertThat(result.id()).isEqualTo(42L);
        assertThat(result.outcome()).isEqualTo(AuditLog.AuditOutcome.SUCCESS);
    }

    @Test
    void getAuditLogsShouldClampNegativePageAndExcessiveSize() {
        when(auditLogRepository.findAll(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 100), 0));

        AuditPageResponse response = auditService.getAuditLogs(-5, 500, null, null, null);

        verify(auditLogRepository).findAll(pageableCaptor.capture());
        Pageable used = pageableCaptor.getValue();
        assertThat(used.getPageNumber()).isEqualTo(0);
        assertThat(used.getPageSize()).isEqualTo(AuditService.MAX_PAGE_SIZE);
        assertThat(used.getSort().getOrderFor("timestamp")).isNotNull();
        assertThat(used.getSort().getOrderFor("timestamp").getDirection()).isEqualTo(Sort.Direction.DESC);
        assertThat(response.totalElements()).isZero();
    }

    @Test
    void getAuditLogsShouldFilterByUserIdWhenProvided() {
        AuditLog entry = sampleEntity(1L, 7L, "LOGIN_SUCCESS", AuditLog.AuditOutcome.SUCCESS);
        when(auditLogRepository.findByUserId(eq(7L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(entry), PageRequest.of(0, 20), 1));

        AuditPageResponse response = auditService.getAuditLogs(0, 20, 7L, null, null);

        assertThat(response.content()).hasSize(1);
        assertThat(response.content().getFirst().userId()).isEqualTo(7L);
        verify(auditLogRepository).findByUserId(eq(7L), any(Pageable.class));
    }

    @Test
    void getAuditLogsShouldFilterByActionWhenProvided() {
        AuditLog entry = sampleEntity(2L, 1L, "MISSION_INTERCEPT", AuditLog.AuditOutcome.SUCCESS);
        when(auditLogRepository.findByActionContainingIgnoreCase(eq("intercept"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(entry), PageRequest.of(0, 20), 1));

        AuditPageResponse response = auditService.getAuditLogs(0, 20, null, " intercept ", null);

        assertThat(response.content()).hasSize(1);
        verify(auditLogRepository).findByActionContainingIgnoreCase(eq("intercept"), any(Pageable.class));
    }

    @Test
    void getAuditLogsShouldFilterByOutcomeWhenProvided() {
        AuditLog entry = sampleEntity(3L, 2L, "ACCESS_DENIED", AuditLog.AuditOutcome.DENIED);
        when(auditLogRepository.findByOutcome(eq(AuditLog.AuditOutcome.DENIED), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(entry), PageRequest.of(0, 20), 1));

        AuditPageResponse response = auditService.getAuditLogs(0, 20, null, null, AuditLog.AuditOutcome.DENIED);

        assertThat(response.content()).hasSize(1);
        assertThat(response.content().getFirst().outcome()).isEqualTo(AuditLog.AuditOutcome.DENIED);
    }

    @Test
    void getAuditLogByIdShouldThrowWhenNotFound() {
        when(auditLogRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> auditService.getAuditLogById(999L))
                .isInstanceOf(NoSuchElementException.class)
                .hasMessageContaining("999");
    }

    private AuditLog sampleEntity(Long id, Long userId, String action, AuditLog.AuditOutcome outcome) {
        return AuditLog.builder()
                .id(id)
                .userId(userId)
                .userEmail("user@aegis.mil")
                .userRole("COMMANDER")
                .action(action)
                .outcome(outcome)
                .timestamp(LocalDateTime.now(ZoneOffset.UTC))
                .build();
    }
}