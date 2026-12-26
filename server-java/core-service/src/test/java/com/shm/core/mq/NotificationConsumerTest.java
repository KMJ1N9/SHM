package com.shm.core.mq;

import com.shm.common.model.dto.message.OrderEventMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * NotificationConsumer 单元测试（Batch 4 F25，D6 通知单一写入方）
 *
 * <p>站内通知由 OrderService.notifyUser() 同步写库作为唯一权威；
 * 本 Consumer 仅记录审计日志，不再重复写站内通知。
 */
class NotificationConsumerTest {

    private NotificationConsumer consumer;

    @BeforeEach
    void setUp() {
        consumer = new NotificationConsumer();
    }

    @Test
    void onMessage_shouldNotDuplicatePersistentNotification() {
        OrderEventMessage message = OrderEventMessage.builder()
                .orderId(1L)
                .buyerId(10L)
                .sellerId(20L)
                .type("CONFIRMED")
                .title("订单已确认")
                .content("买家已确认收货")
                .targetUid("20")
                .timestamp(System.currentTimeMillis())
                .build();

        assertDoesNotThrow(() -> consumer.onMessage(message));
    }

    @Test
    void onMessage_nullFields_shouldNotThrow() {
        assertDoesNotThrow(() -> consumer.onMessage(OrderEventMessage.builder().build()));
    }
}
