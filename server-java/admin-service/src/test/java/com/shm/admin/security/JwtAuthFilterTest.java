package com.shm.admin.security;

import com.shm.common.model.entity.User;
import com.shm.common.util.JwtUtil;
import com.shm.admin.mapper.UserMapper;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * admin-service JwtAuthFilter 单元测试（Batch 9 F50）
 *
 * <p>验证 D1 状态码策略：业务错误 HTTP 200 + body.code，含 data:null。
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("Admin JwtAuthFilter — 鉴权与状态码契约")
class JwtAuthFilterTest {

    private static final String ACCESS_SECRET = "dGVzdC1hY2Nlc3Mtc2VjcmV0LWtleS0zMi1jaGFycw==";
    private static final String REFRESH_SECRET = "dGVzdC1yZWZyZXNoLXNlY3JldC1rZXktMzItY2hhcnM=";

    @Mock
    private UserMapper userMapper;
    @Mock
    private FilterChain chain;

    private JwtAuthFilter filter;
    private JwtUtil jwtUtil;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil(ACCESS_SECRET, REFRESH_SECRET);
        filter = new JwtAuthFilter(jwtUtil, userMapper, "");
    }

    @Test
    @DisplayName("缺失 Authorization → HTTP 200 + code:1001 + data:null")
    void missingToken_shouldReturn200With1001() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/admin/dashboard");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        String body = response.getContentAsString();
        assertTrue(body.contains("\"code\":1001"), body);
        assertTrue(body.contains("\"data\":null"), body);
        verifyNoInteractions(chain);
    }

    @Test
    @DisplayName("无效 Token → HTTP 200 + code:1002")
    void invalidToken_shouldReturn200With1002() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/admin/dashboard");
        request.addHeader("Authorization", "Bearer invalid.jwt.token");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"code\":1002"));
        verifyNoInteractions(chain);
    }

    @Test
    @DisplayName("合法 Token 且角色为 user（无管理权限）→ HTTP 500 + code:5002（D1：code>=5000 保留 500）")
    void nonAdminRole_shouldReturn500With5002() throws Exception {
        String token = jwtUtil.generateAccessToken(7L, "user", 0);
        User user = new User();
        user.setId(7L);
        user.setPhone("13800000007");
        user.setRole("user");
        user.setStatus("active");
        user.setTokenVersion(0);
        when(userMapper.findById(7L)).thenReturn(user);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/admin/dashboard");
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        assertEquals(500, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"code\":5002"));
        assertTrue(response.getContentAsString().contains("\"data\":null"));
        verifyNoInteractions(chain);
    }
}
