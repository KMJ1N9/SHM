package com.shm.im.controller;

import com.shm.im.config.ImConfig;
import com.shm.im.service.TencentImService;
import com.shm.im.service.UserSigService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

/**
 * InternalImController 单元测试（Batch 9 F50）
 *
 * <p>验证 UserSig 响应含 sdkAppId、IM REST 失败统一映射 6004。
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("InternalImController — IM 内部 API")
class InternalImControllerTest {

    @Mock
    private UserSigService userSigService;
    @Mock
    private TencentImService tencentImService;

    private InternalImController controller;

    @BeforeEach
    void setUp() {
        ImConfig imConfig = new ImConfig();
        imConfig.setSdkAppId(1400000000L);
        controller = new InternalImController(userSigService, tencentImService, imConfig);
    }

    @Test
    @DisplayName("usersig 返回 userId/userSig/sdkAppId")
    void generateUserSig_shouldReturnSdkAppId() {
        when(userSigService.generateUserSig("42")).thenReturn("sig-value");

        Map<String, Object> result = controller.generateUserSig("42");

        assertEquals(0, result.get("code"));
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) result.get("data");
        assertEquals("42", data.get("userId"));
        assertEquals("sig-value", data.get("userSig"));
        assertEquals(1400000000L, ((Number) data.get("sdkAppId")).longValue());
    }

    @Test
    @DisplayName("importAccount：IM ErrorCode 非 0 映射为 6004")
    void importAccount_shouldMapImErrorTo6004() {
        when(tencentImService.importAccount(anyString(), any(), any()))
                .thenReturn(Map.of("ErrorCode", 70001, "ErrorInfo", "invalid sig"));

        Map<String, Object> result = controller.importAccount("42", "nick", null);
        assertEquals(6004, result.get("code"));
        assertEquals("invalid sig", result.get("message"));
    }

    @Test
    @DisplayName("sendSystemMessage：成功透传 IM 响应")
    void sendSystemMessage_shouldReturnOk() {
        when(tencentImService.sendSystemMessage(eq("42"), eq("标题"), eq("内容"), any()))
                .thenReturn(Map.of("ErrorCode", 0));

        Map<String, Object> result = controller.sendSystemMessage("42", "标题", "内容", 100L);
        assertEquals(0, result.get("code"));
    }

    @Test
    @DisplayName("sendBatch：IM 错误映射为 6004")
    void sendBatch_shouldMapImErrorTo6004() {
        when(tencentImService.sendBatchSystemMessage(anyList(), anyString(), anyString(), any()))
                .thenReturn(Map.of("ErrorCode", -1, "ErrorInfo", "batch failed"));

        Map<String, Object> result = controller.sendBatch(List.of("1", "2"), "标题", "内容");
        assertEquals(6004, result.get("code"));
    }
}
