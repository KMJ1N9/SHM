package com.shm.admin.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * AdminExceptionHandler 单元测试（Batch 9 F50）
 */
@DisplayName("AdminExceptionHandler — 权限边界异常")
class AdminExceptionHandlerTest {

    @Test
    @DisplayName("AccessDeniedException → HTTP 403 + code:5002 + data:null")
    void handleAccessDenied_shouldReturn403AndRoleRequired() {
        var response = new AdminExceptionHandler().handleAccessDenied(new AccessDeniedException("denied"));

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        Map<String, Object> body = response.getBody();
        assertNotNull(body);
        assertEquals(5002, body.get("code"));
        assertTrue(body.containsKey("data"));
        assertNull(body.get("data"));
    }
}
