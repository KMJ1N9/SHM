package com.shm.gateway.config;

import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import com.shm.gateway.filter.JwtAuthGatewayFilter;
import com.shm.gateway.filter.TraceIdFilter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.http.server.reactive.MockServerHttpResponse;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SentinelFlowFilter / SentinelGatewayConfig 单元测试（Batch 6 F32、F33）
 *
 * <p>验证 D9 统一流控机制：两套配置共用 FlowRuleManager 的资源名，
 * filter 顺序位于 TraceIdFilter 与 JwtAuthGatewayFilter 之间，
 * 限流响应按 D1/D5 返回 HTTP 200 + code:4002 + data:null。
 */
@DisplayName("SentinelFlowFilter — Gateway 统一限流")
class SentinelFlowFilterTest {

    private SentinelFlowFilter filter;

    @BeforeEach
    void setUp() {
        filter = new SentinelFlowFilter(new StaticTracerProvider());
        FlowRuleManager.loadRules(List.of());
    }

    @AfterEach
    void tearDown() {
        FlowRuleManager.loadRules(List.of());
    }

    /** Tracing 未配置时返回 null，模拟 {@code ObjectProvider.getIfAvailable()} */
    private static class StaticTracerProvider implements ObjectProvider<io.micrometer.tracing.Tracer> {
        @Override
        public io.micrometer.tracing.Tracer getIfAvailable() {
            return null;
        }

        @Override
        public io.micrometer.tracing.Tracer getObject() {
            return null;
        }

        @Override
        public io.micrometer.tracing.Tracer getObject(Object... args) {
            return null;
        }
    }

    private MockServerWebExchange exchange(String path) {
        return MockServerWebExchange.from(
                MockServerHttpRequest.method(HttpMethod.GET, path));
    }

    @Test
    @DisplayName("Filter 顺序：TraceIdFilter(-3) < SentinelFlowFilter(-2) < JwtAuthGatewayFilter(-1)")
    void filterOrder_shouldRunAfterTraceIdAndBeforeJwt() {
        assertEquals(-2, filter.getOrder());
        assertTrue(filter.getOrder() > new TraceIdFilter(new StaticTracerProvider()).getOrder());
        assertTrue(filter.getOrder() < new JwtAuthGatewayFilter(null, null).getOrder());
    }

    @Test
    @DisplayName("默认规则注册：sensitive-api=10 QPS，normal-api=60 QPS")
    void sentinelGatewayConfig_shouldRegisterFlowRulesForSharedResources() {
        new SentinelGatewayConfig().run();

        var rules = FlowRuleManager.getRules();
        assertEquals(2, rules.size());
        FlowRule sensitive = rules.stream()
                .filter(r -> SentinelConstants.RESOURCE_SENSITIVE.equals(r.getResource()))
                .findFirst().orElseThrow();
        FlowRule normal = rules.stream()
                .filter(r -> SentinelConstants.RESOURCE_NORMAL.equals(r.getResource()))
                .findFirst().orElseThrow();
        assertEquals(10.0, sensitive.getCount());
        assertEquals(60.0, normal.getCount());
        assertEquals(RuleConstant.FLOW_GRADE_QPS, sensitive.getGrade());
        assertEquals(RuleConstant.FLOW_GRADE_QPS, normal.getGrade());
    }

    @Test
    @DisplayName("触发限流：HTTP 200 + code:4002 + data:null")
    void rateLimited_shouldReturnUnifiedBlockResponse() {
        FlowRule rule = new FlowRule(SentinelConstants.RESOURCE_SENSITIVE);
        rule.setGrade(RuleConstant.FLOW_GRADE_QPS);
        rule.setCount(1.0);
        FlowRuleManager.loadRules(List.of(rule));

        AtomicInteger chainHits = new AtomicInteger();
        WebFilterChain chain = ex -> {
            chainHits.incrementAndGet();
            return Mono.empty();
        };

        filter.filter(exchange("/api/orders"), chain).block();
        assertEquals(1, chainHits.get());

        MockServerWebExchange blocked = exchange("/api/orders");
        filter.filter(blocked, chain).block();

        assertEquals(1, chainHits.get(), "超出 QPS 的请求不应进入下游");
        MockServerHttpResponse response = blocked.getResponse();
        assertEquals(HttpStatus.OK, response.getStatusCode());
        String body = response.getBodyAsString().block();
        assertNotNull(body);
        assertTrue(body.contains("\"code\":4002"), body);
        assertTrue(body.contains("\"data\":null"), body);
        assertEquals(SentinelConstants.BLOCK_RESPONSE, body);
    }

    @Test
    @DisplayName("白名单与健康检查路径不触发限流")
    void whitelist_shouldBypassRateLimit() {
        FlowRule rule = new FlowRule(SentinelConstants.RESOURCE_NORMAL);
        rule.setGrade(RuleConstant.FLOW_GRADE_QPS);
        rule.setCount(0.0);
        FlowRuleManager.loadRules(List.of(rule));

        AtomicInteger chainHits = new AtomicInteger();
        WebFilterChain chain = ex -> {
            chainHits.incrementAndGet();
            return Mono.empty();
        };

        filter.filter(exchange("/api/auth/login"), chain).block();
        filter.filter(exchange("/api/health"), chain).block();
        filter.filter(exchange("/internal/im/push"), chain).block();
        assertEquals(3, chainHits.get());
    }
}
