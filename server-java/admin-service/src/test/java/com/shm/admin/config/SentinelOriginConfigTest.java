package com.shm.admin.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * SentinelOriginConfig 单元测试（Batch 9 F50）
 */
@DisplayName("SentinelOriginConfig — Sentinel 请求来源解析")
class SentinelOriginConfigTest {

    private final SentinelOriginConfig parser = new SentinelOriginConfig();

    @Test
    @DisplayName("X-User-Role=admin（含大小写变体）→ admin")
    void shouldParseAdminRole() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-User-Role", "ADMIN");
        assertEquals("admin", parser.parseOrigin(request));
    }

    @Test
    @DisplayName("其他角色或缺失请求头 → 默认 user")
    void shouldDefaultToUserRole() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        assertEquals("user", parser.parseOrigin(request));
        request.addHeader("X-User-Role", "cs");
        assertEquals("user", parser.parseOrigin(request));
    }
}
