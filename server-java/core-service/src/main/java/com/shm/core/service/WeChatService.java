package com.shm.core.service;

import org.springframework.beans.factory.annotation.Autowired;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shm.common.exception.BusinessException;
import com.shm.common.exception.ErrorCode;
import com.shm.core.config.AppConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 微信小程序服务（Batch 9 F53：生产环境真实微信 API）
 *
 * <p>凭证仅从 {@code app.wechat.app-id / app.wechat.app-secret}（环境变量
 * {@code WX_APPID} / {@code WX_SECRET}）读取，不更换、不硬编码任何密钥。
 *
 * <ul>
 *   <li>dev/test 且 code 以 {@code mock_} 开头 → 保留 mock 手机号分支，供本地联调</li>
 *   <li>{@link #code2Session(String)} → {@code sns/jscode2session}，换取 openid / session_key</li>
 *   <li>{@link #getPhoneNumber(String)} → {@code wxa/business/getuserphonenumber}，换取手机号</li>
 * </ul>
 *
 * <p>所有微信 API 失败统一抛 {@code WECHAT_API_FAILED(6003)}，日志仅输出脱敏信息。
 */
@Service
public class WeChatService {

    private static final Logger log = LoggerFactory.getLogger(WeChatService.class);

    private static final String WX_API_BASE = "https://api.weixin.qq.com";
    private static final String CODE2SESSION_URL = WX_API_BASE
            + "/sns/jscode2session?appid=%s&secret=%s&js_code=%s&grant_type=authorization_code";
    private static final String ACCESS_TOKEN_URL = WX_API_BASE
            + "/cgi-bin/token?grant_type=client_credential&appid=%s&secret=%s";
    private static final String PHONE_NUMBER_URL = WX_API_BASE
            + "/wxa/business/getuserphonenumber?access_token=%s";

    private final AppConfig appConfig;
    private final Environment env;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /** access_token 简单内存缓存（过期前 5 分钟主动刷新） */
    private volatile String cachedAccessToken;
    private volatile long accessTokenExpiresAt;

    @Autowired
    public WeChatService(AppConfig appConfig, Environment env) {
        this(appConfig, env, new RestTemplate());
    }

    /** 供单元测试注入 Mock RestTemplate */
    public WeChatService(AppConfig appConfig, Environment env, RestTemplate restTemplate) {
        this.appConfig = appConfig;
        this.env = env;
        this.restTemplate = restTemplate;
    }

    /**
     * 用微信 getPhoneNumber code 换取手机号
     *
     * @param code 前端 wx.getPhoneNumber 返回的 code
     * @return 手机号（纯数字）
     * @throws BusinessException 微信 API 调用失败或参数错误
     */
    public String getPhoneNumber(String code) {
        if (code == null || code.isBlank()) {
            throw new BusinessException(ErrorCode.WECHAT_API_FAILED, "获取手机号失败，请稍后重试");
        }

        // dev/test 环境保留 mock 分支，便于本地联调
        if (isDevOrTest() && code.startsWith("mock_")) {
            String phone = code.replace("mock_", "");
            log.debug("WeChat mock login: phone={}", maskPhone(phone));
            return phone;
        }

        // 生产环境拒绝 mock code，并校验凭证配置
        if (code.startsWith("mock_")) {
            log.warn("生产环境拒绝 mock 手机号登录");
            throw new BusinessException(ErrorCode.WECHAT_API_FAILED, "获取手机号失败，请稍后重试");
        }
        requireCredentials("获取手机号失败，请稍后重试");

        String accessToken = getAccessToken();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        JsonNode resp = postForJson(String.format(PHONE_NUMBER_URL, urlEncode(accessToken)),
                new HttpEntity<>(body, headers), "getPhoneNumber");
        int errCode = resp.path("errcode").asInt(0);
        if (errCode != 0) {
            log.warn("微信 getPhoneNumber 失败: errcode={}, errmsg={}", errCode, resp.path("errmsg").asText(""));
            throw new BusinessException(ErrorCode.WECHAT_API_FAILED, "获取手机号失败，请稍后重试");
        }
        String phone = resp.path("phone_info").path("phoneNumber").asText("");
        if (phone.isBlank()) {
            log.warn("微信 getPhoneNumber 返回空手机号");
            throw new BusinessException(ErrorCode.WECHAT_API_FAILED, "获取手机号失败，请稍后重试");
        }
        log.info("微信手机号获取成功: phone={}", maskPhone(phone));
        return phone;
    }

    /**
     * 小程序 code2Session：用 wx.login 的 code 换取 openid / session_key
     *
     * @param code wx.login 返回的 code
     * @return 含 openid、session_key（及可选 unionid）的 Map
     * @throws BusinessException 微信 API 调用失败
     */
    public Map<String, Object> code2Session(String code) {
        if (code == null || code.isBlank()) {
            throw new BusinessException(ErrorCode.WECHAT_API_FAILED, "微信登录失败，请稍后重试");
        }
        requireCredentials("微信登录失败，请稍后重试");

        String url = String.format(CODE2SESSION_URL,
                urlEncode(appConfig.getWechat().getAppId()),
                urlEncode(appConfig.getWechat().getAppSecret()),
                urlEncode(code));
        JsonNode resp = getForJson(url, "code2Session");
        if (resp.hasNonNull("errcode") && resp.get("errcode").asInt(0) != 0) {
            log.warn("微信 code2Session 失败: errcode={}, errmsg={}",
                    resp.get("errcode").asInt(), resp.path("errmsg").asText(""));
            throw new BusinessException(ErrorCode.WECHAT_API_FAILED, "微信登录失败，请稍后重试");
        }
        String openid = resp.path("openid").asText("");
        String sessionKey = resp.path("session_key").asText("");
        if (openid.isBlank() || sessionKey.isBlank()) {
            log.warn("微信 code2Session 返回缺少 openid/session_key");
            throw new BusinessException(ErrorCode.WECHAT_API_FAILED, "微信登录失败，请稍后重试");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("openid", openid);
        result.put("session_key", sessionKey);
        if (resp.hasNonNull("unionid")) {
            result.put("unionid", resp.get("unionid").asText());
        }
        log.info("微信 code2Session 成功: openid={}", maskOpenId(openid));
        return result;
    }

    /** 获取并缓存微信接口调用凭证 access_token */
    private String getAccessToken() {
        long now = System.currentTimeMillis();
        if (cachedAccessToken != null && now < accessTokenExpiresAt) {
            return cachedAccessToken;
        }
        String url = String.format(ACCESS_TOKEN_URL,
                urlEncode(appConfig.getWechat().getAppId()),
                urlEncode(appConfig.getWechat().getAppSecret()));
        JsonNode resp = getForJson(url, "access_token");
        int errCode = resp.path("errcode").asInt(0);
        String token = resp.path("access_token").asText("");
        int expiresIn = resp.path("expires_in").asInt(7200);
        if (errCode != 0 || token.isBlank()) {
            log.warn("微信 access_token 获取失败: errcode={}", errCode);
            throw new BusinessException(ErrorCode.WECHAT_API_FAILED, "微信服务暂不可用，请稍后重试");
        }
        cachedAccessToken = token;
        accessTokenExpiresAt = now + Math.max(60, expiresIn - 300) * 1000L;
        return token;
    }

    private void requireCredentials(String errorMessage) {
        String appId = appConfig.getWechat().getAppId();
        String appSecret = appConfig.getWechat().getAppSecret();
        if (appId == null || appId.isBlank() || appSecret == null || appSecret.isBlank()) {
            log.warn("微信登录凭证未配置（WX_APPID / WX_SECRET）");
            throw new BusinessException(ErrorCode.WECHAT_API_FAILED, errorMessage);
        }
    }

    private JsonNode getForJson(String url, String apiName) {
        try {
            String raw = restTemplate.getForObject(url, String.class);
            return parseJson(raw, apiName);
        } catch (RestClientException e) {
            log.warn("微信 {} 网络请求失败: {}", apiName, e.getMessage());
            throw new BusinessException(ErrorCode.WECHAT_API_FAILED, "微信服务暂不可用，请稍后重试");
        }
    }

    private JsonNode postForJson(String url, HttpEntity<Map<String, Object>> entity, String apiName) {
        try {
            String raw = restTemplate.postForObject(url, entity, String.class);
            return parseJson(raw, apiName);
        } catch (RestClientException e) {
            log.warn("微信 {} 网络请求失败: {}", apiName, e.getMessage());
            throw new BusinessException(ErrorCode.WECHAT_API_FAILED, "微信服务暂不可用，请稍后重试");
        }
    }

    private JsonNode parseJson(String raw, String apiName) {
        if (raw == null || raw.isBlank()) {
            log.warn("微信 {} 返回空响应", apiName);
            throw new BusinessException(ErrorCode.WECHAT_API_FAILED, "微信服务暂不可用，请稍后重试");
        }
        try {
            return objectMapper.readTree(raw);
        } catch (Exception e) {
            log.warn("微信 {} 响应解析失败", apiName);
            throw new BusinessException(ErrorCode.WECHAT_API_FAILED, "微信服务暂不可用，请稍后重试");
        }
    }

    private String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private String maskPhone(String phone) {
        return phone.replaceAll("(\\d{3})\\d{4}(\\d{4})", "$1****$2");
    }

    private String maskOpenId(String openid) {
        return openid.length() <= 6 ? "***" : openid.substring(0, 4) + "***" + openid.substring(openid.length() - 2);
    }

    private boolean isDevOrTest() {
        return env.acceptsProfiles(Profiles.of("dev", "test"));
    }
}
