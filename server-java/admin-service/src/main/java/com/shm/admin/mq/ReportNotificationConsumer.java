package com.shm.admin.mq;

import com.shm.common.model.dto.message.ReportEventMessage;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 举报事件审计消费者 — 消费 shm-report-event 主题
 *
 * <p>按 D6：站内通知由 ReportService / ReportAdminService / UserAdminService
 * 同步写库作为唯一权威；本 Consumer 仅按 action 记录审计日志，
 * 不再重复写站内通知（避免 ban/credit_change 后出现多余 report_result 通知）。
 */
@Service
@ConditionalOnProperty(name = "rocketmq.enabled", havingValue = "true")
@RocketMQMessageListener(
        topic = "shm-report-event",
        consumerGroup = "${rocketmq.consumer.group:shm-admin-consumer}",
        selectorExpression = "*"
)
public class ReportNotificationConsumer implements RocketMQListener<ReportEventMessage> {

    private static final Logger log = LoggerFactory.getLogger(ReportNotificationConsumer.class);

    @Override
    public void onMessage(ReportEventMessage message) {
        String action = message.getAction() == null ? "UNKNOWN" : message.getAction();
        int targetCount = message.getTargetUids() != null ? message.getTargetUids().size() : 0;
        switch (action) {
            case ReportEventMessage.ACTION_NEW_REPORT ->
                    log.info("[audit] 新举报事件: reportId={}, targetCount={}",
                            message.getReportId(), targetCount);
            case ReportEventMessage.ACTION_REPORT_RESOLVED ->
                    log.info("[audit] 举报裁决事件: reportId={}, targetCount={}",
                            message.getReportId(), targetCount);
            case ReportEventMessage.ACTION_PRODUCT_OFF_SHELF ->
                    log.info("[audit] 商品下架事件: targetCount={}", targetCount);
            default ->
                    log.info("[audit] 举报事件: reportId={}, action={}, targetCount={}",
                            message.getReportId(), action, targetCount);
        }
    }
}
