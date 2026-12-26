package com.shm.core.mq;

import com.shm.common.model.dto.message.OrderEventMessage;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 订单事件审计消费者 — 消费 shm-order-event 主题
 *
 * <p>按 D6：站内通知由 OrderService.notifyUser() 同步写库作为唯一权威；
 * 本 Consumer 仅记录 trace 日志，不再重复写站内通知。
 * MQ 仅用于 ImPushOrderConsumer 推送 IM 实时消息与本审计日志。
 */
@Service
@ConditionalOnProperty(name = "rocketmq.enabled", havingValue = "true")
@RocketMQMessageListener(
        topic = "shm-order-event",
        consumerGroup = "${rocketmq.consumer.group:shm-core-consumer}",
        selectorExpression = "*"
)
public class NotificationConsumer implements RocketMQListener<OrderEventMessage> {

    private static final Logger log = LoggerFactory.getLogger(NotificationConsumer.class);

    @Override
    public void onMessage(OrderEventMessage message) {
        log.info("[audit] 订单事件已消费（站内通知由 OrderService 同步写库）: "
                        + "orderId={}, type={}, targetUid={}, title={}",
                message.getOrderId(), message.getType(), message.getTargetUid(), message.getTitle());
    }
}
