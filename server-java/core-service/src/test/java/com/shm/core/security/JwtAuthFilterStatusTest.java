package com.shm.core.security;

import com.shm.common.util.JwtUtil;
import com.shm.core.repository.UserRepository;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * core-service JwtAuthFilter HTTP 状态契约测试（Batch 9 F50，D1）
 *
 * <p>与 GlobalExceptionHandler 对齐：业务错误统一 HTTP 200 + body.code + data:null。
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("Core JwtAuthFilter — 状态码契约")
class JwtAuthFilterStatusTest {

    private static final String ACCESS_SECRET = "dGVzdC1hY2Nlc3Mtc2VjcmV0LWtleS0zMi1jaGFycw==";
    private static final String REFRESH_SECRET = "dGVzdC1yZWZyZXNoLXNlY3JldC1rZXktMzItY2hhcnM=";

    @Mock
    private UserRepository userRepo;
    @Mock
    private StringRedisTemplate redis;
    @Mock
    private FilterChain chain;

    private JwtAuthFilter filter;
    private JwtUtil jwtUtil;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil(ACCESS_SECRET, REFRESH_SECRET);
        filter = new JwtAuthFilter(jwtUtil, userRepo, redis);
    }

    @Test
    @DisplayName("缺失 Authorization → HTTP 200 + code:1001 + data:null")
    void missingToken_shouldReturn200With1001() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/products");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"code\":1001"));
        assertTrue(response.getContentAsString().contains("\"data\":null"));
        verifyNoInteractions(chain);
    }

    @Test
    @DisplayName("无效 Token → HTTP 200 + code:1002")
    void invalidToken_shouldReturn200With1002() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/products");
        request.addHeader("Authorization", "Bearer bad.token.value");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"code\":1002"));
        verifyNoInteractions(chain);
    }
}
