package com.shm.core.task;

import com.shm.common.model.entity.Notification;
import com.shm.common.model.entity.Order;
import com.shm.core.mapper.OrderMapper;
import com.shm.core.repository.NotificationRepository;
import com.shm.core.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 订单超时自动取消定时任务（Phase 14）
 *
 * <p>每 60 秒扫描超过 24 小时未处理的 pending / met_pending 订单，自动取消并恢复商品状态，
 * 同步写入买卖双方站内通知（D6：站内通知同步写库为唯一权威）。
 */
@Component
public class OrderTimeoutTask {

    private static final Logger log = LoggerFactory.getLogger(OrderTimeoutTask.class);

    private final OrderMapper orderMapper;
    private final ProductRepository productRepository;
    private final NotificationRepository notificationRepository;

    public OrderTimeoutTask(OrderMapper orderMapper, ProductRepository productRepository,
                            NotificationRepository notificationRepository) {
        this.orderMapper = orderMapper;
        this.productRepository = productRepository;
        this.notificationRepository = notificationRepository;
    }

    @Scheduled(fixedDelay = 60_000) // 60 seconds
    @Transactional
    public void cancelTimeoutOrders() {
        LocalDateTime cutoff = LocalDateTime.now().minusHours(24);
        List<Order> timeoutOrders = orderMapper.selectPendingOlderThan(cutoff);
        if (timeoutOrders.isEmpty()) {
            return;
        }

        log.info("发现 {} 个超时订单，开始自动取消", timeoutOrders.size());
        for (Order order : timeoutOrders) {
            orderMapper.cancelTimeout(order.getId(), "system");
            productRepository.updateStatus(order.getProductId(), "active");
            notifyUser(order.getBuyerId(), "订单已自动取消",
                    "订单超时未处理，系统已自动取消并释放商品", order.getId());
            notifyUser(order.getSellerId(), "订单已自动取消",
                    "买家超时未处理，系统已自动取消订单，商品已恢复在售", order.getId());
            log.info("超时订单已自动取消: orderId={}, productId={}",
                    order.getId(), order.getProductId());
        }
    }

    /** 同步写入站内通知（D6：不重复投递 MQ） */
    private void notifyUser(Long userId, String title, String content, Long orderId) {
        Notification notification = Notification.builder()
                .userId(userId)
                .type("order_update")
                .title(title)
                .content(content)
                .isRead(false)
                .metadata("{\"order_id\":" + orderId + "}")
                .build();
        notificationRepository.insert(notification);
    }
}
