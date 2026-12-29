package com.shm.core.mapper;

import com.shm.common.model.entity.Order;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * 订单 Mapper（对应 orders 表，复杂查询在 OrderMapper.xml）
 */
@Mapper
public interface OrderMapper {

    @Select("SELECT id, product_id, buyer_id, seller_id, status, cancelled_by, met_initiated_by, idempotent_key, product_snapshot, met_at, confirmed_at, created_at, updated_at FROM orders WHERE id = #{id}")
    Order findById(Long id);

    /** 带悲观锁查询（用于 confirmOrder/cancelOrder 防并发） */
    @Select("SELECT id, product_id, buyer_id, seller_id, status, cancelled_by, met_initiated_by, idempotent_key, product_snapshot, met_at, confirmed_at, created_at, updated_at FROM orders WHERE id = #{id} FOR UPDATE")
    Order findByIdForUpdate(Long id);

    @Insert("INSERT INTO orders (product_id, buyer_id, seller_id, status, idempotent_key, product_snapshot) " +
            "VALUES (#{productId}, #{buyerId}, #{sellerId}, #{status}, #{idempotentKey}, #{productSnapshot})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Order order);

    /**
     * 动态更新订单状态字段：仅更新非 null 字段，避免部分更新时把其它列覆盖为 NULL。
     * 需要显式清空 met_initiated_by 时调用 {@link #clearMetInitiatedBy(Long)}。
     */
    @Update("<script>" +
            "UPDATE orders <set>" +
            "<if test='status != null'>status = #{status},</if>" +
            "<if test='cancelledBy != null'>cancelled_by = #{cancelledBy},</if>" +
            "<if test='metInitiatedBy != null'>met_initiated_by = #{metInitiatedBy},</if>" +
            "<if test='metAt != null'>met_at = #{metAt},</if>" +
            "<if test='confirmedAt != null'>confirmed_at = #{confirmedAt},</if>" +
            "updated_at = NOW()" +
            "</set> WHERE id = #{id}</script>")
    int updateStatus(Order order);

    /** 显式清空面交发起人标记（确认面交 / 撤回 / 取消订单） */
    @Update("UPDATE orders SET met_initiated_by = NULL, updated_at = NOW() WHERE id = #{id}")
    int clearMetInitiatedBy(@Param("id") Long id);

    @Select("SELECT id, product_id, buyer_id, seller_id, status, cancelled_by, met_initiated_by, idempotent_key, product_snapshot, met_at, confirmed_at, created_at, updated_at FROM orders WHERE idempotent_key = #{key}")
    Order findByIdempotentKey(String key);

    /**
     * 查询买家与商品之间仍在进行中的订单（下单幂等判定）。
     * 终态（cancelled / timeout / completed）订单不参与幂等，允许取消后重新购买。
     */
    @Select("SELECT id, product_id, buyer_id, seller_id, status, cancelled_by, met_initiated_by, idempotent_key, product_snapshot, met_at, confirmed_at, created_at, updated_at FROM orders " +
            "WHERE buyer_id = #{buyerId} AND product_id = #{productId} " +
            "AND status IN ('pending','met_pending','met','disputed') " +
            "ORDER BY id DESC LIMIT 1")
    Order findActiveByBuyerAndProduct(@Param("buyerId") Long buyerId, @Param("productId") Long productId);

    /**
     * 按用户角色查询订单列表 — 实现在 OrderMapper.xml
     */
    List<Order> listByUserRole(@Param("userId") Long userId, @Param("role") String role,
                                @Param("status") String status, @Param("offset") int offset, @Param("limit") int limit);

    /**
     * 按用户角色计数 — 实现在 OrderMapper.xml
     */
    long countByUserRole(@Param("userId") Long userId, @Param("role") String role, @Param("status") String status);

    /**
     * 查询超时未处理的 pending 订单（Phase 14: 订单超时自动取消）
     */
    @Select("SELECT id, product_id, buyer_id, seller_id, status, cancelled_by, met_initiated_by, idempotent_key, product_snapshot, met_at, confirmed_at, created_at, updated_at FROM orders WHERE status IN ('pending','met_pending') AND created_at < #{cutoff}")
    List<Order> selectPendingOlderThan(@Param("cutoff") java.time.LocalDateTime cutoff);

    /**
     * 超时取消订单（Phase 14）
     */
    @Update("UPDATE orders SET status = 'cancelled', cancelled_by = #{cancelledBy}, met_initiated_by = NULL, updated_at = NOW() WHERE id = #{id}")
    int cancelTimeout(@Param("id") Long id, @Param("cancelledBy") String cancelledBy);
}
