package com.aegis.audit;

import com.aegis.audit.entity.AuditLog;
import com.aegis.audit.repository.AuditLogRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class AuditServiceApplicationTests {

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Test
    void contextLoads() {
        assertThat(auditLogRepository).isNotNull();
    }

    @Test
    void appendOnlySaveAndPaginatedReadWorksOnH2() {
        AuditLog saved = auditLogRepository.save(AuditLog.builder()
                .userId(1L)
                .userEmail("cmd@aegis.mil")
                .userRole("COMMANDER")
                .action("MISSION_INTERCEPT_AUTHORIZED")
                .resourceType("MISSION")
                .resourceId("MSN-TEST-01")
                .outcome(AuditLog.AuditOutcome.SUCCESS)
                .details("Test integrazione H2")
                .sourceIp("127.0.0.1")
                .build());

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getTimestamp()).isNotNull();

        Page<AuditLog> page = auditLogRepository.findAll(PageRequest.of(0, 10));
        assertThat(page.getTotalElements()).isGreaterThanOrEqualTo(1);
    }
}