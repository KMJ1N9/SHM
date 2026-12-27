package com.shm.common.model.dto.order;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 创建订单请求（与 Node.js orderService.create 参数一致）
 *
 * <p>JacksonConfig 已配置 SNAKE_CASE 双向，显式 {@code @JsonProperty} 仅用于兼容 camelCase 字段。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreateOrderRequest {

    @NotNull(message = "商品 ID 不能为空")
    @JsonProperty("product_id")
    private Long productId;
}
