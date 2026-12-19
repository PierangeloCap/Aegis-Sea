package com.aegis.audit.controller;

import com.aegis.audit.dto.AuditLogDto;
import com.aegis.audit.dto.AuditPageResponse;
import com.aegis.audit.entity.AuditLog;
import com.aegis.audit.service.AuditService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.NoSuchElementException;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuditController.class)
class AuditControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuditService auditService;

    private AuditLogDto sampleDto() {
        return new AuditLogDto(
                1L, 1L, "cmd@aegis.mil", "COMMANDER", "MISSION_INTERCEPT_AUTHORIZED",
                "MISSION", "MSN-01", AuditLog.AuditOutcome.SUCCESS,
                "Autorizzata intercettazione", "127.0.0.1", LocalDateTime.now(ZoneOffset.UTC));
    }

    @Test
    void recordEventShouldReturn201WhenValid() throws Exception {
        when(auditService.recordEvent(any())).thenReturn(sampleDto());

        mockMvc.perform(post("/api/audit")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "userId": 1,
                          "userEmail": "cmd@aegis.mil",
                          "userRole": "COMMANDER",
                          "action": "MISSION_INTERCEPT_AUTHORIZED",
                          "resourceType": "MISSION",
                          "resourceId": "MSN-01",
                          "outcome": "SUCCESS",
                          "details": "Autorizzata intercettazione"
                        }
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.action").value("MISSION_INTERCEPT_AUTHORIZED"))
                .andExpect(jsonPath("$.outcome").value("SUCCESS"));
    }

    @Test
    void recordEventShouldReturn400WithFieldsWhenInvalid() throws Exception {
        mockMvc.perform(post("/api/audit")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "userRole": "",
                          "action": ""
                        }
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Validation failed"))
                .andExpect(jsonPath("$.fields.userRole").exists())
                .andExpect(jsonPath("$.fields.action").exists())
                .andExpect(jsonPath("$.fields.outcome").exists());
    }

    @Test
    void getAuditLogsShouldReturn200ForCommander() throws Exception {
        AuditPageResponse page = new AuditPageResponse(List.of(sampleDto()), 0, 20, 1, 1, true, true);
        when(auditService.getAuditLogs(0, 20, null, null, null)).thenReturn(page);

        mockMvc.perform(get("/api/audit")
                .header("X-User-Role", "COMMANDER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].action").value("MISSION_INTERCEPT_AUTHORIZED"));
    }

    @Test
    void getAuditLogsShouldReturn200ForSuperAdmin() throws Exception {
        AuditPageResponse page = new AuditPageResponse(List.of(sampleDto()), 0, 20, 1, 1, true, true);
        when(auditService.getAuditLogs(0, 20, null, null, null)).thenReturn(page);

        mockMvc.perform(get("/api/audit")
                .header("X-User-Role", "SUPER_ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void getAuditLogsShouldReturn403ForOperator() throws Exception {
        mockMvc.perform(get("/api/audit")
                .header("X-User-Role", "OPERATOR"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        verify(auditService, never()).getAuditLogs(anyInt(), anyInt(), any(), any(), any());
    }

    @Test
    void getAuditLogsShouldReturn401WhenRoleHeaderMissing() throws Exception {
        mockMvc.perform(get("/api/audit"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        verify(auditService, never()).getAuditLogs(anyInt(), anyInt(), any(), any(), any());
    }

    @Test
    void getAuditLogByIdShouldReturn404WhenNotFound() throws Exception {
        when(auditService.getAuditLogById(999L))
                .thenThrow(new NoSuchElementException("Record di audit non trovato con ID: 999"));

        mockMvc.perform(get("/api/audit/999")
                .header("X-User-Role", "SUPER_ADMIN"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void deleteAuditLogShouldReturn405MethodNotAllowed() throws Exception {
        mockMvc.perform(delete("/api/audit/1")
                .header("X-User-Role", "SUPER_ADMIN"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405));
    }

    @Test
    void putAuditLogShouldReturn405MethodNotAllowed() throws Exception {
        mockMvc.perform(put("/api/audit/1")
                .header("X-User-Role", "SUPER_ADMIN")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405));
    }
}