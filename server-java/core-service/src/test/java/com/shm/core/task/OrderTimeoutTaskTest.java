package com.shm.core.task;

import com.shm.common.model.entity.Notification;
import com.shm.common.model.entity.Order;
import com.shm.core.mapper.OrderMapper;
import com.shm.core.repository.NotificationRepository;
import com.shm.core.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * OrderTimeoutTask 单元测试（Batch 1 F10/F11）
 *
 * <p>验证超时自动取消清空 met_initiated_by、恢复商品状态并同步通知买卖双方。
 */
@ExtendWith(MockitoExtension.class)
class OrderTimeoutTaskTest {

    @Mock
    private OrderMapper orderMapper;
    @Mock
    private ProductRepository productRepository;
    @Mock
    private NotificationRepository notificationRepository;

    private OrderTimeoutTask task;

    @BeforeEach
    void setUp() {
        task = new OrderTimeoutTask(orderMapper, productRepository, notificationRepository);
    }

    @Test
    void cancelTimeoutOrders_shouldCancelRestoreProductAndNotifyBothParties() {
        Order order = Order.builder()
                .id(1L).productId(100L).buyerId(10L).sellerId(20L)
                .status("met_pending").metInitiatedBy(10L)
                .createdAt(LocalDateTime.now().minusHours(25))
                .build();
        when(orderMapper.selectPendingOlderThan(any())).thenReturn(List.of(order));

        task.cancelTimeoutOrders();

        verify(orderMapper).cancelTimeout(1L, "system");
        verify(productRepository).updateStatus(100L, "active");

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository, times(2)).insert(captor.capture());
        List<Notification> notifications = captor.getAllValues();
        assertEquals(10L, notifications.get(0).getUserId());
        assertEquals(20L, notifications.get(1).getUserId());
        assertTrue(notifications.stream().allMatch(n -> "订单已自动取消".equals(n.getTitle())));
        assertTrue(notifications.stream().allMatch(n -> "{\"order_id\":1}".equals(n.getMetadata())));
    }

    @Test
    void cancelTimeoutOrders_noTimeoutOrders_shouldDoNothing() {
        when(orderMapper.selectPendingOlderThan(any())).thenReturn(List.of());

        task.cancelTimeoutOrders();

        verify(orderMapper, never()).cancelTimeout(anyLong(), anyString());
        verifyNoInteractions(productRepository, notificationRepository);
    }
}
