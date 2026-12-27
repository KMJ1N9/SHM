package com.shm.im.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shm.im.config.ImConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpEntity;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * TencentImService 单元测试（Batch 9 F50）
 *
 * <p>验证 REST URL 签名参数、请求体结构、错误码透传与异常降级。
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("TencentImService — 腾讯云 IM REST API")
class TencentImServiceTest {

    @Mock
    private UserSigService userSigService;
    @Mock
    private RestTemplate restTemplate;

    private ImConfig imConfig;
    private TencentImService service;

    @BeforeEach
    void setUp() {
        imConfig = new ImConfig();
        imConfig.setSdkAppId(1400000000L);
        imConfig.setAdminAccount("administrator");
        imConfig.setSecretKey("test-secret-key-for-unit-tests-123456");
        service = new TencentImService(imConfig, userSigService, restTemplate, new ObjectMapper());
        when(userSigService.generateUserSig("administrator")).thenReturn("signed-usersig");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> captureBody() {
        ArgumentCaptor<HttpEntity<Map<String, Object>>> captor = ArgumentCaptor.forClass(HttpEntity.class);
        verify(restTemplate).postForObject(anyString(), captor.capture(), eq(Map.class));
        return captor.getValue().getBody();
    }

    @Test
    @DisplayName("importAccount 构造带签名参数 URL 与 UserID/Nick/FaceUrl 请求体")
    void importAccount_shouldBuildSignedUrlAndBody() {
        when(restTemplate.postForObject(anyString(), any(), eq(Map.class)))
                .thenReturn(Map.of("ErrorCode", 0));

        Map<String, Object> result = service.importAccount("42", "张三", "/avatar.png");

        assertEquals(0, result.get("ErrorCode"));
        ArgumentCaptor<String> urlCaptor = ArgumentCaptor.forClass(String.class);
        verify(restTemplate).postForObject(urlCaptor.capture(), any(), eq(Map.class));
        String url = urlCaptor.getValue();
        assertTrue(url.startsWith("https://console.tim.qq.com/v4/im_open_login_svc/account_import?sdkappid=1400000000"));
        assertTrue(url.contains("&identifier=administrator"));
        assertTrue(url.contains("&usersig=signed-usersig"));
        assertTrue(url.contains("&contenttype=json"));

        Map<String, Object> body = captureBody();
        assertEquals("42", body.get("UserID"));
        assertEquals("张三", body.get("Nick"));
        assertEquals("/avatar.png", body.get("FaceUrl"));
    }

    @Test
    @DisplayName("sendSystemMessage 构造 TIMCustomElem 与 extra 字段")
    void sendSystemMessage_shouldUseTimCustomElem() {
        when(restTemplate.postForObject(anyString(), any(), eq(Map.class)))
                .thenReturn(Map.of("ErrorCode", 0));

        Map<String, Object> result = service.sendSystemMessage("42", "订单完成", "请评价",
                Map.of("order_id", 100L));

        assertEquals(0, result.get("ErrorCode"));
        Map<String, Object> body = captureBody();
        assertEquals("administrator", body.get("From_Account"));
        assertEquals("42", body.get("To_Account"));
        List<Map<String, Object>> msgBody = (List<Map<String, Object>>) body.get("MsgBody");
        assertEquals(1, msgBody.size());
        assertEquals("TIMCustomElem", msgBody.get(0).get("MsgType"));
        String dataJson = (String) ((Map<?, ?>) msgBody.get(0).get("MsgContent")).get("Data");
        assertTrue(dataJson.contains("\"type\":\"system\""));
        assertTrue(dataJson.contains("\"order_id\":100"));
    }

    @Test
    @DisplayName("sendBatchSystemMessage 使用 batchsendmsg 端点且 To_Account 为数组")
    void sendBatchSystemMessage_shouldUseBatchEndpoint() {
        when(restTemplate.postForObject(anyString(), any(), eq(Map.class)))
                .thenReturn(Map.of("ErrorCode", 0));

        service.sendBatchSystemMessage(List.of("1", "2"), "系统通知", "内容", null);

        ArgumentCaptor<String> urlCaptor = ArgumentCaptor.forClass(String.class);
        verify(restTemplate).postForObject(urlCaptor.capture(), any(), eq(Map.class));
        assertTrue(urlCaptor.getValue().contains("/v4/openim/batchsendmsg?"));
        assertEquals(List.of("1", "2"), captureBody().get("To_Account"));
    }

    @Test
    @DisplayName("RestClientException 降级为 ErrorCode=-1 而不抛异常")
    void callRestApi_shouldDegradeOnRestClientException() {
        when(restTemplate.postForObject(anyString(), any(), eq(Map.class)))
                .thenThrow(new RestClientException("connection refused"));

        Map<String, Object> result = service.importAccount("42", null, null);

        assertEquals(-1, result.get("ErrorCode"));
        assertTrue(String.valueOf(result.get("ErrorInfo")).contains("connection refused"));
    }

    @Test
    @DisplayName("空响应降级为 ErrorCode=-1")
    void callRestApi_shouldDegradeOnNullResponse() {
        when(restTemplate.postForObject(anyString(), any(), eq(Map.class))).thenReturn(null);

        Map<String, Object> result = service.importAccount("42", null, null);
        assertEquals(-1, result.get("ErrorCode"));
        assertEquals("empty response", result.get("ErrorInfo"));
    }
}
