package com.shm.gateway.config;

import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

/**
 * Sentinel 流控规则初始化（Batch 6 F32，D9 统一机制）
 *
 * <p>与 {@link SentinelFlowFilter} 共用同一套 {@link FlowRuleManager} 规则，
 * 资源名统一为 {@link SentinelConstants#RESOURCE_SENSITIVE} 与
 * {@link SentinelConstants#RESOURCE_NORMAL}：
 * <ul>
 *   <li>{@code sensitive-api}：QPS 10（/api/admin、/api/orders、/api/reports）</li>
 *   <li>{@code normal-api}：QPS 60（其余 /api/**）</li>
 * </ul>
 *
 * <p>规则通过 Nacos 数据源 {@code sentinel-flow-rules} 持久化；
 * 此处仅在 Nacos 未提供规则时加载默认值作为兜底。
 */
@Configuration
public class SentinelGatewayConfig implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(SentinelGatewayConfig.class);

    private static final double GLOBAL_QPS = 60.0;
    private static final double SENSITIVE_QPS = 10.0;

    @Override
    public void run(String... args) {
        if (!FlowRuleManager.getRules().isEmpty()) {
            log.info("[Sentinel Gateway] 检测到 Nacos flow 规则（{} 条），跳过代码默认值",
                    FlowRuleManager.getRules().size());
            return;
        }

        List<FlowRule> rules = new ArrayList<>();
        rules.add(buildRule(SentinelConstants.RESOURCE_SENSITIVE, SENSITIVE_QPS));
        rules.add(buildRule(SentinelConstants.RESOURCE_NORMAL, GLOBAL_QPS));
        FlowRuleManager.loadRules(rules);
        log.info("[Sentinel Gateway] 已加载默认流控规则: sensitive-api={}QPS, normal-api={}QPS",
                SENSITIVE_QPS, GLOBAL_QPS);
    }

    private FlowRule buildRule(String resource, double qps) {
        FlowRule rule = new FlowRule(resource);
        rule.setGrade(RuleConstant.FLOW_GRADE_QPS);
        rule.setCount(qps);
        rule.setControlBehavior(RuleConstant.CONTROL_BEHAVIOR_DEFAULT);
        return rule;
    }
}
