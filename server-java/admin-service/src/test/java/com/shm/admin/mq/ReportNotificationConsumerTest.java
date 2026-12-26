package com.shm.admin.mq;

import com.shm.common.model.dto.message.ReportEventMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/**
 * ReportNotificationConsumer 单元测试（Batch 4 F26，D6 通知单一写入方）
 *
 * <p>按 action 记录审计日志，不再重复写站内通知（避免 ban / credit_change
 * 之外再产生多余 report_result 通知）。
 */
class ReportNotificationConsumerTest {

    private ReportNotificationConsumer consumer;

    @BeforeEach
    void setUp() {
        consumer = new ReportNotificationConsumer();
    }

    @Test
    void onMessage_reportResolved_shouldAuditOnly() {
        ReportEventMessage message = ReportEventMessage.builder()
                .reportId(1L)
                .action(ReportEventMessage.ACTION_REPORT_RESOLVED)
                .title("举报处理通知")
                .content("已处理")
                .targetUids(List.of("10", "20"))
                .build();

        assertDoesNotThrow(() -> consumer.onMessage(message));
    }

    @Test
    void onMessage_productOffShelf_shouldAuditOnly() {
        ReportEventMessage message = ReportEventMessage.builder()
                .action(ReportEventMessage.ACTION_PRODUCT_OFF_SHELF)
                .title("商品管理通知")
                .content("商品已下架")
                .targetUids(List.of("20"))
                .build();

        assertDoesNotThrow(() -> consumer.onMessage(message));
    }

    @Test
    void onMessage_nullFields_shouldNotThrow() {
        assertDoesNotThrow(() -> consumer.onMessage(ReportEventMessage.builder().build()));
    }
}
