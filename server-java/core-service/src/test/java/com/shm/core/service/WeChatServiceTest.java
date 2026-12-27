package com.shm.core.service;

import com.shm.common.exception.BusinessException;
import com.shm.core.config.AppConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpEntity;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * WeChatService 单元测试
 *
 * <p>测试 mock 模式下的手机号解析逻辑（仅 dev/test 环境），无需真实微信 API。
 */
@ExtendWith(MockitoExtension.class)
class WeChatServiceTest {

    @Mock
    private Environment env;

    private WeChatService weChatService;

    @BeforeEach
    void setUp() {
        weChatService = new WeChatService(new AppConfig(), env);
    }

    // ============================================================
    // dev/test 环境 — mock 模式
    // ============================================================

    @Test
    void mockCode_shouldReturnPhoneNumber() {
        givenDevEnvironment();

        String phone = weChatService.getPhoneNumber("mock_13800138000");

        assertEquals("13800138000", phone);
    }

    @Test
    void mockCode_differentPhone_shouldReturnCorrectPhone() {
        givenDevEnvironment();

        String phone = weChatService.getPhoneNumber("mock_18912345678");

        assertEquals("18912345678", phone);
    }

    // ============================================================
    // dev/test 环境 — 非 mock code
    // ============================================================

    @Test
    void nonMockCode_shouldThrowBusinessException() {
        givenDevEnvironment();

        BusinessException ex = assertThrows(BusinessException.class, () ->
                weChatService.getPhoneNumber("real_wechat_code"));

        assertEquals(6003, ex.getCode());
        assertTrue(ex.getMessage().contains("获取手机号失败"));
    }

    @Test
    void nullCode_shouldThrowBusinessException() {
        givenDevEnvironment();

        BusinessException ex = assertThrows(BusinessException.class, () ->
                weChatService.getPhoneNumber(null));

        assertEquals(6003, ex.getCode());
    }

    @Test
    void emptyCode_shouldThrowBusinessException() {
        givenDevEnvironment();

        BusinessException ex = assertThrows(BusinessException.class, () ->
                weChatService.getPhoneNumber(""));

        assertEquals(6003, ex.getCode());
    }

    // ============================================================
    // 边界条件
    // ============================================================

    @Test
    void mockCodeWithUnderscoreInPhone_shouldHandleCorrectly() {
        givenDevEnvironment();

        String phone = weChatService.getPhoneNumber("mock_13800138000");

        assertEquals("13800138000", phone);
    }

    // ============================================================
    // 生产环境 — 拒绝 mock code
    // ============================================================

    @Test
    void productionEnv_mockCode_shouldThrowBusinessException() {
        givenProductionEnvironment();

        BusinessException ex = assertThrows(BusinessException.class, () ->
                weChatService.getPhoneNumber("mock_13800138000"));

        assertEquals(6003, ex.getCode());
        assertTrue(ex.getMessage().contains("获取手机号失败"));
    }

    @Test
    void productionEnv_realCode_shouldThrowBusinessException() {
        givenProductionEnvironment();

        BusinessException ex = assertThrows(BusinessException.class, () ->
                weChatService.getPhoneNumber("real_wechat_code"));

        assertEquals(6003, ex.getCode());
    }

    // ============================================================
    // 生产环境 — 真实微信 API（Batch 9 F53）
    // ============================================================

    @Test
    void code2Session_shouldReturnOpenIdAndSessionKey() {
        givenProductionEnvironment();
        AppConfig config = weChatConfig("wx-test-appid", "wx-test-secret");
        RestTemplate rest = mock(RestTemplate.class);
        when(rest.getForObject(anyString(), eq(String.class)))
                .thenReturn("{\"openid\":\"oABC1234567890\",\"session_key\":\"sk-value\"}");

        Map<String, Object> result = new WeChatService(config, env, rest).code2Session("wx-login-code");

        assertEquals("oABC1234567890", result.get("openid"));
        assertEquals("sk-value", result.get("session_key"));
    }

    @Test
    void code2Session_errorResponse_shouldThrow6003() {
        givenProductionEnvironment();
        RestTemplate rest = mock(RestTemplate.class);
        when(rest.getForObject(anyString(), eq(String.class)))
                .thenReturn("{\"errcode\":40029,\"errmsg\":\"invalid code\"}");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> new WeChatService(weChatConfig("id", "secret"), env, rest).code2Session("bad-code"));
        assertEquals(6003, ex.getCode());
    }

    @Test
    void productionEnv_getPhoneNumber_shouldCallWechatApi() {
        givenProductionEnvironment();
        RestTemplate rest = mock(RestTemplate.class);
        when(rest.getForObject(anyString(), eq(String.class)))
                .thenReturn("{\"access_token\":\"tok\",\"expires_in\":7200}");
        when(rest.postForObject(anyString(), any(HttpEntity.class), eq(String.class)))
                .thenReturn("{\"errcode\":0,\"phone_info\":{\"phoneNumber\":\"13800138000\"}}");

        String phone = new WeChatService(weChatConfig("id", "secret"), env, rest)
                .getPhoneNumber("real-phone-code");

        assertEquals("13800138000", phone);
    }

    private AppConfig weChatConfig(String appId, String appSecret) {
        AppConfig config = new AppConfig();
        config.getWechat().setAppId(appId);
        config.getWechat().setAppSecret(appSecret);
        return config;
    }

    // ============================================================
    // 辅助方法
    // ============================================================

    /** 模拟 dev/test 环境：mock 登录可用 */
    private void givenDevEnvironment() {
        lenient().when(env.acceptsProfiles(any(Profiles.class))).thenReturn(true);
    }

    /** 模拟生产环境：mock 登录被拒绝 */
    private void givenProductionEnvironment() {
        lenient().when(env.acceptsProfiles(any(Profiles.class))).thenReturn(false);
    }
}
