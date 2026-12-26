# SHM 全面修复方案（Java 后端为唯一基准）

> 状态：**待 boss 审核，暂不执行任何代码修改**
> 编制日期：2026-12-26
> 依据：`.workbuddy/memory/codebase/` 7 份逐行精读笔记（全库逐行核实）
> 执行原则：严格按本方案逐条修复，不擅自增删范围、不临时改契约；每批完成后按验收项验证再进入下一批。

---

## 0. 范围、口径与顶层决策

### 0.1 范围口径（boss 明确指示）

- **唯一后端基准**：`server-java/`（common / gateway / core-service / admin-service / im-connector）。
- **同步修复对象**：`miniprogram/src/`、根级 `test-api.py`、`.github/workflows/ci.yml`、`.cursorrules` 及相关滞后文档。
- **明确排除**：`server/`（Node.js 后端）全部代码与测试，包括此前记录的 3 项 Node 专属缺陷（`scheduler.js:53` `cancelled_by='system'` 与旧 ENUM 冲突、`confirmTimeoutOrders()` 未改商品状态与空 catch、Node 207 条测试中的无效断言）。`node-backend.md`、`node-tests.md` 仅作历史归档。
- **不再作为验收条件**：`test-api.py --all` 双端同时通过、Node 错误码语义、Node 状态机。

### 0.2 顶层决策（以下为本方案不可变约束）

| 编号 | 议题 | 决策 | 理由 |
|---|---|---|---|
| D1 | HTTP 状态码策略 | **统一为「业务错误 HTTP 200 + `body.code` 区分」**；`code >= 5000` 与未预期异常保留 500；Spring Security `AccessDeniedException` 403 作为安全边界例外保留 | 微信小程序请求层 `api/index.js` 只看 `body.code`，非 200 会让控制台出现红字；`GlobalExceptionHandler` 注释已明确此约定。改 `JwtAuthFilter` 与 Gateway Sentinel 向其对齐，而不是反过来 |
| D2 | 分页协议 | **以 Java 的偏移分页 `page/pageSize` 为准**，前端 3 处游标分页改为偏移分页，用 `total` 计算 `hasMore` | boss 主业 Java 后端，不改 Java 列表契约 |
| D3 | 排序参数 | **以 Java `ProductMapper.xml` 的 `price_asc/price_desc` 为准**，前端搜索页改参数值 | 同上；Java 侧不动 |
| D4 | 错误码表 | **不新增、不重排、不改 `ErrorCode` 36 个枚举的码值与文案**；仅修正 Sentinel/限流处理器对已有码的误用 | 保持 Java 对外契约稳定；前端按 Java `ErrorCode` 对齐 |
| D5 | Sentinel 码值 | 限流统一用 `ErrorCode.RATE_LIMITED(4002)`；降级统一用 `ErrorCode.SERVICE_UNAVAILABLE(6999)` | 原 4006=`TOO_MANY_IMAGES`、6004=`IM_API_FAILED` 语义冲突 |
| D6 | 站内通知写入方 | **同步写库为唯一权威**；开启 RocketMQ 后消费者不再写站内通知，MQ 仅用于 IM 系统消息推送与死信审计 | 彻底消除 `rocketmq.enabled=true` 时的重复通知，且默认关闭 MQ 时功能完整 |
| D7 | Seata / RocketMQ 默认开关 | **保持 `seata.enabled=false`、`rocketmq.enabled=false` 不变**；补齐开关开启路径的测试与代码正确性 | 避免本地/测试环境强依赖 Nacos/Seata/RocketMQ；是否在生产开启由 boss 决定 |
| D8 | COS 凭证 | 接入腾讯云 STS `GetFederationToken` 返回真实临时凭证；`signKey = HMAC-SHA1(tmpSecretKey, policyBase64)`，附带 `sessionToken` | 消除长期密钥下发前端；前端 `utils/cos.js:286-288` 已具备 `x-cos-security-token` 分支，无需改签名逻辑 |
| D9 | Gateway 限流机制 | **统一收敛到 `SentinelFlowFilter` + `FlowRuleManager`**，`SentinelGatewayConfig` 改为注册同一套 `FlowRule` 并统一资源名 | 消除两套机制并行导致规则不生效 |
| D10 | 测试与 CI | CI 的 `backend-test` 从 Node Vitest **改为 Java Maven 构建+测试**；ESLint 去掉 `|| true` | 主业是 Java，CI 必须守护 Java 改动 |

### 0.3 前置条件（需 boss 配合，不阻塞前 6 批）

1. **腾讯云 STS 子账号权限**：`COS_SECRET_ID/COS_SECRET_KEY` 对应账号需具备 `cam:GetFederationToken` 及 `cos:PutObject` 授权（Batch 5）。
2. **生产微信登录凭证**：`WX_APPID/WX_SECRET`（Batch 9 的 `WeChatService` 生产实现）。
3. **内部 Token**：生产环境必须注入 `INTERNAL_TOKEN`（Batch 5）。

---

## 1. 问题总表（逐行核实，按批次映射）

| 批次 | 编号 | 问题 | 优先级 | 用户/业务影响 |
|---|---|---|---|---|
| B0 | F01 | `ErrorCode.java:6` 注释称「30 个」，实际 36 个；`ErrorCodeTest` 注释分段小计写错 | P2 | 误导维护者 |
| B0 | F02 | `GlobalExceptionHandler.mapHttpStatus()` 与 core/admin `JwtAuthFilter.mapHttpStatus()` 状态码策略冲突 | P1 | 同错误在过滤器阶段与业务阶段 HTTP 状态不同 |
| B0 | F03 | `GlobalBlockHandler`(4006)、`GlobalFallback`(6004)、`SentinelConstants`(4006) 与 `ErrorCode` 撞码，且响应缺 `data`；`JwtAuthGatewayFilter.writeError` 缺 `data` | P1 | 限流被显示成「图片过多」，响应格式不统一 |
| B0 | F04 | `GlobalExceptionHandler.handleUnknown()` 无条件返回异常 detail | P1 | 生产泄露类名/SQL/内部路径 |
| B1 | F05 | `OrderStatus.java` 缺 `MET_PENDING`，注释称与 MySQL ENUM 一致 | P1 | 枚举与 V005 迁移分叉 |
| B1 | F06 | `OrderService.toOrderMap()`(566-596) 未输出 `met_initiated_by` | **P0** | 发起方看不到「撤回面交」、却看到必报错的「确认面交」 |
| B1 | F07 | `OrderMapper.xml` `listByUserRole`/`countByUserRole` 漏 `met_initiated_by`；`OrderMapper.findByIdempotentKey` 漏该列 | P1 | 列表/幂等返回对象字段不完整 |
| B1 | F08 | `OrderMapper.updateStatus` 全字段无条件覆盖 | P1 | 只 set 部分字段时其余字段被写 NULL，可能抹掉面交发起人与确认时间 |
| B1 | F09 | `OrderService.confirmMetInternal()`(330-347) `notifyUser(userId, ...)` 通知当前确认方而非原发起方 | P1 | 原发起方收不到「对方已确认」 |
| B1 | F10 | `OrderMapper.cancelTimeout` 未清空 `met_initiated_by` | P2 | 超时取消订单残留面交发起人 |
| B1 | F11 | `OrderTimeoutTask` 超时取消不写站内通知、类注释仍写「pending 订单」 | P2 | 用户不知道订单被系统取消 |
| B1 | F12 | `OrderService` 状态机全用字符串字面量 `"met_pending"`；类注释 37、41-46 行状态机描述过时 | P2 | 拼写错误无法编译期发现，文档误导 |
| B2 | F13 | `pages/index/index.vue` 游标分页 | **P0** | 首页第 20 条后刷不出，商品曝光被截断 |
| B2 | F14 | `pages/order/list.vue` 游标分页；无 `met_pending` 独立 Tab | **P0** | 超 20 笔订单「消失」，无法评价/举报/售后 |
| B2 | F15 | `pages/user/reviews.vue` 游标分页（与同接口 `user/profile.vue` 不一致） | P1 | 超过 20 条评价加载不出 |
| B2 | F16 | `pages/search/index.vue:206-207` 传 `priceAsc/priceDesc` | P1 | 价格排序静默失效，回退按最新 |
| B2 | F17 | `OrderSummaryCard.vue:265-285`、`order/list.vue:484-508` 缺 `.status-met_pending` 样式 | P2 | 「待确认面交」徽章无配色，不易辨识 |
| B2 | F18 | `OrderSummaryCard.vue:60` `cancelled_by !== 'buyer'` 一律显示「卖家」 | P2 | 系统超时取消显示「卖家取消」，引发投诉 |
| B3 | F19 | `pages/product/detail.vue` 下单错误分支按旧码 3004/3005/4009 匹配 | P1 | 下单失败提示与操作不符 |
| B3 | F20 | `pages/order/components/ReviewModal.vue:119,122` 按 3006/3001 判重复评价与状态错误 | P1 | 重复评价提示错位（Java `ALREADY_REVIEWED=3005`、`ORDER_STATUS_INVALID=3003`） |
| B3 | F21 | `pages/report/submit.vue:213` 按 `err.code === 3006` 判重复举报 | P1 | 重复举报提示错位（Java `DUPLICATE_REPORT=3008`） |
| B3 | F22 | `test-api.py` 断言仍按 Node 契约（`sellerInfo`、`"order" in data`、`creditScore`、`--all`） | P1 | 以 Java 为基准运行必然失败 |
| B4 | F23 | `ReportMapper.countActiveByReporter()` 查 `'investigating'`（DB ENUM 为 `'processing'`），且 `<if>` 条件在 productId/orderId 均 null 时跨全部统计 | P1 | 重复举报防刷失效，工单被灌水 |
| B4 | F24 | `ReportAdminService.pushImMessage()`(246-258) 未设 `reportId`/`action` | P1 | 通知 `metadata.report_id=null`，点通知跳不到举报单 |
| B4 | F25 | 开启 MQ 后 `OrderService.notifyUser()` 与 `NotificationConsumer` 重复写站内通知 | P1 | 同一事件用户收到两条相同通知 |
| B4 | F26 | 开启 MQ 后 `resolveTicket()` 已写 `ban`/`credit_change`，`ReportNotificationConsumer` 再写 `report_result`；商品下架也走 `shm-report-event` 被写成 `report_result` | P1 | 通知重复且语义错配 |
| B4 | F27 | `UserAdminService.banUser/unbanUser` 未写站内通知与 IM 消息；`notification/index.vue:114-121` 缺 `ban` Tab | P2 | 封禁用户无说明、通知分类找不到 |
| B4 | F28 | `admin.ReportMapper.findDetailById` 未过滤 `deleted_at` | P2 | 已软删除举报详情仍可查 |
| B5 | F29 | `CosService.buildRealCredential()`(100-144) 下发长期 `secretId/secretKey`、`sessionToken=""` | **P1 安全** | 长期密钥泄露可致存储滥用与费用损失 |
| B5 | F30 | admin 与 im-connector 的 `InternalAuthInterceptor` 在 `internal.token` 空时直接放行 | **P1 安全** | 内部 API 无鉴权，可伪造用户处罚/IM 推送 |
| B5 | F31 | `GatewayConfig` `refresh-secret` 默认空串会抛 `WeakKeyException` | P2 | 配置缺失时启动失败且不清晰 |
| B6 | F32 | `SentinelFlowFilter`(SphU, `sensitive-api`/`normal-api`) 与 `SentinelGatewayConfig`(GatewayFlowRule, `sensitive-api`/`global-api`) 双机制不一致 | P1 | 限流规则可能不生效，热点期流量直击 DB |
| B6 | F33 | `TraceIdFilter.java:22-23` 注释顺序过时；`SentinelFlowFilter=HIGHEST_PRECEDENCE` 导致限流日志无 TraceId | P2 | 排障链路断裂 |
| B6 | F34 | `gateway/application.yml` `reactor.netty: TRACE`、`gateway: DEBUG`、Zipkin 采样 1.0；`logback-spring.xml` 缺 FILE appender | P2 | 生产日志噪声大、文件日志缺失 |
| B7 | F35 | `StaticResourceConfig`、`UploadController`、`ImageServingController` 三份重复 `resolveImageDir()`；`StaticResourceConfig` 注释误导 | P2 | 路径探测逻辑改一处漏两处 |
| B7 | F36 | `UserSigService.deflate()` 单次 4096 字节缓冲，非循环写满实现 | P2 | 极端输入下签名截断 |
| B7 | F37 | 健康检查三套实现：core `"UP"`、admin/im `"healthy"` | P2 | 运维探针/契约不统一 |
| B7 | F38 | 多处 DTO 注释（`RefreshRequest:12-13`、`CreateOrderRequest:13` 等）称 Jackson 驼峰反序列化，实际 `SNAKE_CASE` 双向 | P2 | 维护者误加重复 `@JsonProperty` |
| B8 | F39 | `chat/detail.vue:399` `onLoad` 注册 IM 监听，冷启动未就绪漏注册且 `onShow` 不补注册 | P2 | 冷启动进聊天收不到新消息 |
| B8 | F40 | `chat/list.vue` `onMounted` 注册会话监听无 `off()` 且未就绪漏注册 | P2 | 监听泄漏/漏消息 |
| B8 | F41 | `report/detail.vue:232` `previewImage.current` 传数字索引而非 URL | P2 | 证据预览可能开错图 |
| B8 | F42 | `utils/im.js` `LOG_LEVEL=0` 生产 DEBUG、`TIM.create({ SDKAppID: 1600145841 })` 占位值 | P2 | 生产日志泄露聊天内容、SDKAppID 占位 |
| B8 | F43 | `utils/cos.js:219` `uploadToServer()` 硬编码 `http://localhost:3000` | P2 | 依赖 `resolveImageUrl()` 间接替换，脆弱 |
| B8 | F44 | `pages/about/index.vue` 技术栈仍写 Node.js + Express | P2 | 对外展示与实际不符 |
| B8 | F45 | `pages/error/network.vue`、`not-found.vue` 预留未挂载 | P2 | 网络故障无兜底页面 |
| B8 | F46 | `pages/admin/tickets.vue` 裁决无 `penalty` 选择项，无法直接封禁用户（Java 已支持） | P2 | 管理端能力缺失 |
| B8 | F47 | `pages/notification/index.vue` `checkUnread()` 仅检查已加载列表、`loadMore()` 依赖 `total` | P2 | 未读角标可能不准 |
| B8 | F48 | `api/index.js` `callRefreshAPI()` 刷新 Token 后只写 Storage 不同步 Pinia（现由 `store/user.js:initAuth` 兜底） | P2 | 并发刷新后 Store 状态短暂滞后 |
| B9 | F49 | `CoreServiceE2ETest`、`OrderServiceTest`、`ProductServiceTest`、`GlobalBlockHandlerTest`、`SeataIntegrationTest` 多处断言滞后；`JwtUtilTest`、`JwtAuthGatewayFilterTest` 名实不符 | P1 | Java 回归无有效护栏 |
| B9 | F50 | `CosService`、`TencentImService`、`UploadController`、`ImageServingController`、`InternalImController`、`InternalAuthInterceptor`、`JwtAuthFilter`、`AdminExceptionHandler`、`SentinelOriginConfig`、`ReportNotificationConsumer` 无单测 | P2 | 安全/存储链路无测试覆盖 |
| B9 | F51 | `.github/workflows/ci.yml` 无 Java Maven job，且两条 ESLint 带 `\|\| true` | P1 | Java 改动无 CI 阻断 |
| B9 | F52 | `.cursorrules:66-67` 旧路径 `miniprogram/`；`CLAUDE.md`、`docs/双后端切换说明.md`、`server-java/README.md`、`docs/tech-debt.md` 滞后 | P2 | 规则/文档与实现脱节 |
| B9 | F53 | `WeChatService` 生产环境真实微信换取 code 为 TODO，仅 dev/test 允许 `mock_` | P1 | 生产环境无法登录 |

> 合计 **53 项已核实问题**（含历史笔记中全部注释/测试/工程质量项），按 B0~B9 十批执行。

---

## 2. 分批详细修复方案

### Batch 0：公共契约与错误响应统一（F01~F04）

**F01 `ErrorCode.java` 注释修正**
- 文件：`server-java/common/.../exception/ErrorCode.java:6`
- 改法：类注释改为「统一错误码枚举（共 36 个）」，删除 Node 一致性表述；`ErrorCodeTest.java` 分段注释小计修正为 1+4+6+8+8+3+6=36。

**F02 HTTP 状态码策略统一（D1）**
- 文件：
  - `server-java/core-service/.../security/JwtAuthFilter.java:262-270`
  - `server-java/admin-service/.../security/JwtAuthFilter.java:236-243`
- 改法：两处 `mapHttpStatus(int code)` 统一改为与 `GlobalExceptionHandler.mapHttpStatus()` 一致：
  ```java
  private int mapHttpStatus(int code) {
      return code >= 5000 ? 500 : 200;
  }
  ```
- 保留 `AdminExceptionHandler` 对 `AccessDeniedException` 的 403（安全边界例外，在类注释中说明）。
- 验证：`JwtAuthFilterRedisTest`、`UserAdminControllerTest` 及新增过滤器单测断言 `200 + body.code`。

**F03 Sentinel 错误码与响应体统一（D5）**
- 文件：
  - `common/.../sentinel/GlobalBlockHandler.java:31,45`
  - `common/.../sentinel/GlobalFallback.java:29`
  - `gateway/.../config/SentinelConstants.java:15-16`
  - `gateway/.../filter/JwtAuthGatewayFilter.java:156-173`
  - `gateway/.../config/SentinelBlockHandlerConfig.java`
  - `gateway/.../config/SentinelFlowFilter.java`
- 改法：
  - `GlobalBlockHandler` 两处返回 `Map.of("code", ErrorCode.RATE_LIMITED.getCode(), "message", ..., "data", JSONObject.NULL 或 null)` —— 注意 `Map.of` 不允许 null，改用 `LinkedHashMap` put `"data", null` 或 `ResponseBuilder.error(ErrorCode.RATE_LIMITED.getCode(), msg)`（推荐后者，直接复用统一构建器，天然含 `data:null`）。
  - `GlobalFallback.handleFallback` 改用 `ResponseBuilder.error(ErrorCode.SERVICE_UNAVAILABLE.getCode(), "服务暂时不可用，请稍后再试")`。
  - `SentinelConstants.BLOCK_RESPONSE` 改为 `{"code":4002,"message":"请求过于频繁，请稍后再试","data":null}`；注释去掉 Node 表述。
  - `SentinelBlockHandlerConfig`、`SentinelFlowFilter` 的 HTTP 状态按 D1 改为 `HttpStatus.OK`（200）；若担心监控丢失，日志中记录 `rate_limited` 指标，不改 HTTP 状态。
  - `JwtAuthGatewayFilter.writeError()`：`Map.of("code", code, "message", message)` 改为含 `"data", null` 的 `LinkedHashMap`，兜底字符串同步补 `"data":null`。
- 同步测试：`common/.../GlobalBlockHandlerTest.java` 断言改 `4002`、`SERVICE_UNAVAILABLE(6999)` 与 `data` 字段；`gateway/.../JwtAuthGatewayFilterTest` 补 `data` 字段断言。

**F04 异常详情按环境暴露**
- 文件：`common/.../exception/GlobalExceptionHandler.java:60-72`
- 改法：注入 `Environment env`，仅当 active profile 包含 `dev` 或 `test` 时构造 `detail`，生产传 `null`：
  ```java
  private final Environment env; // 构造器注入
  boolean expose = Arrays.asList(env.getActiveProfiles()).stream()
          .anyMatch(p -> p.equals("dev") || p.equals("test"));
  String detail = expose ? buildDetail(e) : null;
  ```
- 验证：新增 `GlobalExceptionHandlerTest` 分别以 dev/prod profile 断言 `detail` 非空/为 null。

---

### Batch 1：订单状态机与面交双向确认（F05~F12）

**F05 枚举补齐与 F12 字面量收敛**
- 文件：`common/.../model/enums/OrderStatus.java`
- 改法：新增 `MET_PENDING("met_pending")`，注释改为「与 `V005__alter_orders_met_pending.sql` 保持一致」；`OrderService.java` 中所有 `"met_pending"` 字面量替换为 `OrderStatus.MET_PENDING.getValue()`；类注释第 37 行与 41-46 行状态机图更新为 `pending ↔ met_pending → met → completed/cancelled`（双方同时发起自动确认）。

**F06 详情页按钮字段补齐（P0）**
- 文件：`core-service/.../service/OrderService.java:566-596`（`toOrderMap()`）
- 改法：在返回的 Map 中补一行：
  ```java
  map.put("met_initiated_by", o.getMetInitiatedBy());
  ```
- 前端 `pages/order/detail.vue:153-163` 无需改动（逻辑已正确）；补齐后发起方看到「撤回面交」、对方看到「确认面交」。

**F07 查询补列**
- 文件：`core-service/src/main/resources/mapper/OrderMapper.xml:12-14`、`core-service/.../mapper/OrderMapper.java:29`
- 改法：两处 SELECT 列清单补 `o.met_initiated_by` / `met_initiated_by`（与 `findById:14`、`findByIdForUpdate:18` 一致）。

**F08 `updateStatus` 改动态更新 + 显式清空语义**
- 文件：`core-service/.../mapper/OrderMapper.java:26-27`
- 改法：拆成 3 个语义明确的方法，避免 null 值无法区分「不改」与「置空」：
  1. `updateStatus(Order)` 改为 `<script>` 动态 `<set>`：
     ```java
     @Update("<script>" +
             "UPDATE orders <set>" +
             "<if test='status != null'>status = #{status},</if>" +
             "<if test='cancelledBy != null'>cancelled_by = #{cancelledBy},</if>" +
             "<if test='metInitiatedBy != null'>met_initiated_by = #{metInitiatedBy},</if>" +
             "<if test='metAt != null'>met_at = #{metAt},</if>" +
             "<if test='confirmedAt != null'>confirmed_at = #{confirmedAt},</if>" +
             "updated_at = NOW()" +
             "</set> WHERE id = #{id}</script>")
     ```
  2. `clearMetInitiatedBy(@Param("id") Long id)`：`UPDATE orders SET met_initiated_by = NULL, updated_at = NOW() WHERE id = #{id}`，供 `confirmMetInternal()` 与 `cancelMetPending()` 调用。
  3. `cancelTimeout` 增加 `met_initiated_by = NULL`（合并 F10）。
- 调用方核对：`OrderService.initiateMet/confirmMetInternal/cancelMetPending/confirm/cancel` 逐处确认写入字段与清空调用，写 `OrderRepositoryIntegrationTest` 覆盖「只改 status 不清空 met_initiated_by」与「显式清空」。

**F09 面交确认通知对象修正**
- 文件：`core-service/.../service/OrderService.java:330-347`（`confirmMetInternal`）
- 改法：保存原发起方 `Long initiatorId = order.getMetInitiatedBy()`，写库后 `notifyUser(initiatorId, "面交已确认", ...)`，让原发起方收到「对方已确认」；确认方通过自身操作结果已知晓，不再重复通知。补 `OrderServiceTest` 断言通知目标为原发起方。

**F10 / F11 超时取消清理与通知**
- 文件：`core-service/.../mapper/OrderMapper.java:52-53`、`core-service/.../task/OrderTimeoutTask.java`
- 改法：`cancelTimeout` SQL 补 `met_initiated_by = NULL`；`OrderTimeoutTask` 取消成功后调用 `notifyUser(order.getBuyerId(), "订单已自动取消", "订单超时未处理，系统已自动取消并释放商品")` 与卖家通知（沿用 F06 后单一同步写库路径 D6），类注释同步包含 `met_pending`。

**Batch 1 验收**
- `OrderRepositoryIntegrationTest` 新增 4 条：`listByUserRole` 返回 `met_initiated_by`、`findByIdempotentKey` 返回该列、`updateStatus` 部分更新不清空其它字段、`clearMetInitiatedBy` 生效。
- `OrderServiceTest` 新增双向面交 6 条：发起、重复发起拒绝、对方确认自动转 `met`、发起方撤回、确认通知发给原发起方、超时取消清理。
- 手工：`met_pending` 下发起方看到「撤回面交」、对方看到「确认面交」，撤回后回到 `pending`。

---

### Batch 2：分页、排序与订单视觉契约（F13~F18）

> 统一按 D2/D3 修改前端，Java 分页与排序契约不变。

**F13 `pages/index/index.vue`**
- 现状：`cursor` ref + `limit:20,cursor` + `data.cursor/data.hasMore`（行 134-186 附近）。
- 改法：改为 `page` ref（初始 1）、`total` ref；`loadProducts(reset)` 传 `{ page, pageSize: 20, sort: 'latest', ...filters }`；成功后：
  ```js
  const list = data.list || [];
  list.value = reset ? list : list.value.concat(list);
  total.value = Number(data.total || 0);
  page.value += 1;
  hasMore.value = list.value.length < total.value;
  ```
  下拉刷新/筛选切换时 `reset=true` 重置 `page=1`。

**F14 `pages/order/list.vue`**
- 现状：`fetchOrders` 用 `limit/cursor`，行 212-213 读 `result.cursor/hasMore`。
- 改法：改为 `page/pageSize=20` + `result.total` 计算 `hasMore`；`statusTabs` 增加 `met_pending`（「待确认面交」），与 Java `OrderController.list()` 的 `status` 过滤对齐；同步检查 `role` 参数传递。

**F15 `pages/user/reviews.vue`**
- 现状：行 233-234 读 `result.cursor/hasMore`。
- 改法：改 `{ page, pageSize: 20 }` + `result.total` 计算 `hasMore`，与 `pages/user/profile.vue` 的调用一致；`summary` 保持从 `result.summary` 读取。

**F16 `pages/search/index.vue:206-207`**
- 改法：`sortTabs` 的 value 由 `priceAsc/priceDesc` 改为 `price_asc/price_desc`（`latest` 不变）。

**F17 状态样式**
- 文件：`pages/order/components/OrderSummaryCard.vue:265-285`、`pages/order/list.vue:484-508`
- 改法：补 `.status-met_pending` 配色（与 `status-pending` 区分，使用 `tokens.scss` 既有语义令牌，不新增硬编码色值）。

**F18 系统取消文案**
- 文件：`pages/order/components/OrderSummaryCard.vue:60`
- 改法：三分支 `cancelled_by === 'buyer' ? '买家' : cancelled_by === 'system' ? '系统' : '卖家'`，未知值回退「卖家」。

**Batch 2 验收**：`search/index.vue` 价格升降序生效；首页、订单列表、我的评价均可加载超过 20 条；`met_pending` 订单有独立 Tab 与徽章配色；超时取消显示「系统取消」。

---

### Batch 3：错误码文案与接口脚本对齐（F19~F22）

> 按 D4 不改 Java `ErrorCode`，全部对齐到 Java 语义。

| 文件 | 现状 | 改为（Java `ErrorCode` 语义） |
|---|---|---|
| `pages/product/detail.vue` 错误分支 | 匹配 `3004/3005/4009` | `3001` 已下单、`3002` 商品不可交易、`3007` 不能买自己、`4008` 信誉分不足发布、`4009` 信誉分不足交易；其余直接展示后端 `err.message` |
| `pages/order/components/ReviewModal.vue:119,122` | `3006` 判重复、`3001` 判状态 | `3005` 重复评价、`3003` 状态非法、`3004` 不能评价自己；优先展示后端 `message` |
| `pages/report/submit.vue:213` | `err.code === 3006` | `err.code === 3008`（`DUPLICATE_REPORT`） |

**F22 `test-api.py`**
- 移除 `--all` / `node` 分支与双后端对比输出（D0 口径）。
- 断言按 Java 契约修正：
  - `test_product_detail:211`：`sellerInfo` → `seller`；
  - `test_create_order:242`：`"order" in data` → Java `OrderController.create()` 直接返回订单 Map，改断言 `data.id` / `data.product_id`；
  - `test_me:171`：`creditScore` → `credit_score` 并补断言；
  - `test_initiate_met:278` 保留（Java 有 `/met/initiate`）。
- 默认 BASE 固定 `http://127.0.0.1:8080/api`。

**Batch 3 验收**：以 Java Gateway 启动后 `python test-api.py` 全部用例通过；前端 3 处错误提示与 Java `message` 一致。

---

### Batch 4：举报、处罚与通知链路（F23~F28）

**F23 举报重复检测**
- 文件：`core-service/.../mapper/ReportMapper.java:37-47`
- 改法：
  - `'investigating'` → `'processing'`；
  - `<if>` 条件改为精确匹配目标组合，避免 productId/orderId 均 null 时跨全部统计：
    ```xml
    <if test='productId != null'> AND product_id = #{productId} </if>
    <if test='productId == null'> AND product_id IS NULL </if>
    <if test='orderId != null'> AND order_id = #{orderId} </if>
    <if test='orderId == null'> AND order_id IS NULL </if>
    ```
- 同步 `ReportServiceTest` 补「processing 状态下重复举报抛 `DUPLICATE_REPORT(3008)`」与「不同 productId 不误判」用例。

**F24 举报事件补齐 `reportId/action`**
- 文件：`common/.../model/dto/message/ReportEventMessage.java`、`admin-service/.../service/ReportAdminService.java:246-258`、`admin-service/.../service/ProductAdminService.java`
- 改法：
  - `ReportEventMessage` 增加 `action` 字段（取值常量 `NEW_REPORT` / `REPORT_RESOLVED` / `PRODUCT_OFF_SHELF`）；
  - `pushImMessage()` 补 `.reportId(ticketId)` 与 `.action("REPORT_RESOLVED")`；
  - `ProductAdminService.offShelfProduct()` 发送时设 `.action("PRODUCT_OFF_SHELF")`，`reportId` 为 null；
  - `ReportService.create()` 发送 `NEW_REPORT` 时设 `.action("NEW_REPORT")`。
- 同步 `ReportAdminServiceTest` 补断言 `reportId`、`action` 非空；`ImPushReportConsumerTest` 验证 `extra.report_id` 正确。

**F25 / F26 通知单一写入方（D6）**
- 文件：`core-service/.../mq/NotificationConsumer.java`、`admin-service/.../mq/ReportNotificationConsumer.java`、`core-service/.../service/OrderService.java:630-661`、`admin-service/.../service/ReportAdminService.java:125-237`
- 改法：
  - `NotificationConsumer`：删除 `notificationRepo.insert()` 写库逻辑，改为仅记录 trace 日志（或直接移除该 Consumer 并在 `OrderEventPublisher` 注释中说明 `shm-order-event` 仅用于 IM 推送）；`NotificationConsumerTest` 同步更新。
  - `ReportNotificationConsumer`：删除站内 `notificationMapper.insert()` 写库逻辑，改为按 `action` 记录审计日志；所有站内通知均由 `OrderService.notifyUser()`、`ReportService.create()`、`ReportAdminService.resolveTicket()`、`UserAdminService` 同步写入。
  - `ImPushOrderConsumer` / `ImPushReportConsumer` 保持仅推 IM 系统消息，按 `action` 区分文案（`PRODUCT_OFF_SHELF` 用下架文案，不使用「举报结果」文案）。
- 验收：开启 `rocketmq.enabled=true` 跑完整链路，每事件站内通知恰好 1 条、IM 消息恰好 1 条，且通知 metadata 中的 `report_id` 非空。

**F27 封禁通知与前端 Tab**
- 后端：`UserAdminService.banUser/unbanUser` 在事务成功后调用 `notificationMapper.insert()` 写 `type="ban"` 通知（ban 文案含原因、unban 文案含恢复提示）；并在 `admin-service` 补对应单测。
- 前端：`pages/notification/index.vue:114-121` 类型 Tab 增加 `{ key: 'ban', label: '账号处罚' }`；`NotificationType` 枚举（common）确认已含 `ban`，若无则补。

**F28 举报详情软删除过滤**
- 文件：`admin-service/src/main/resources/mapper/ReportMapper.xml`（`findDetailById`）
- 改法：WHERE 条件补 `AND r.deleted_at IS NULL`。

---

### Batch 5：安全加固（F29~F31）

**F29 真实 STS 临时凭证（D8）**
- 文件：`server-java/im-connector/pom.xml`、`im-connector/.../service/CosService.java:99-144`、`im-connector/.../config/CosConfig.java`
- 改法：
  - 引入腾讯云 STS SDK（如 `com.tencentcloudapi:tencentcloud-sdk-java-sts`），通过 `CosConfig` 读取 `secretId/secretKey/durationSeconds`；
  - `buildRealCredential()` 调用 `GetFederationTokenRequest`，`Policy` 限定 resource 为 `qcs::cos:{region}:uid/{appId}:{bucket}/{prefix}*`、action 为 `name/cos:PostObject`、effect `allow`；`DurationSeconds = cosConfig.getDurationSeconds()`；
  - 用返回的 `Credentials.tmpSecretId/tmpSecretKey/sessionToken` 构造 `credentials` Map；`signKey = hmacSha1(tmpSecretKey, policyBase64)`；
  - 保留 `policy` 的 `expiration` 与 `conditions`（`bucket`、`Content-Type` starts-with `image/`、`content-length-range 1..uploadMaxSize`、`key` starts-with `user_{userId}/`）；
  - `isMock` 判定保留（dev 强制 mock 不变），类注释删除「简化版 STS」表述。
- 新增 `CosServiceTest`：mock STS 客户端验证 `tmpSecretId/tmpSecretKey/sessionToken` 均来自 STS 响应且 policy 条件包含用户前缀；禁止长期密钥出现在返回 Map 中。
- 前端 `utils/cos.js:286-288` 已带 `x-cos-security-token`，无需改动。

**F30 内部 Token 强制校验**
- 文件：`admin-service/.../config/InternalAuthConfig.java`、`im-connector/.../config/InternalAuthInterceptor.java` 与 `InternalAuthConfig.java`
- 改法：
  - `InternalAuthInterceptor` 构造器接收 `expectedToken` 与 `allowEmpty`（仅 `dev`/`test` profile 为 true）；
  - 生产 profile 下 `expectedToken` 为空时 `enabled=true` 且所有 `/internal/**` 一律拒绝（返回 401 + `{code:1001,message:"未授权的内部 API 访问",data:null}`），或启动即抛 `IllegalStateException("internal.token must be configured in prod")`——**选后者，fail-fast**；
  - 同步 `InternalTokenRequestInterceptor` 保证 Feign 调用带同一 token。
- 新增 `InternalAuthInterceptorTest`：空 token + prod 拒绝、dev 放行、token 不匹配 401、匹配放行。

**F31 Gateway 启动校验**
- 文件：`gateway/.../config/GatewayConfig.java`
- 改法：构造 `JwtUtil` 前显式校验 `jwt.access-secret` 与 `jwt.refresh-secret` 长度 ≥ 32 字节（或至少满足 HS256 256bit），缺失时抛带明确字段名的 `IllegalStateException`，替代底层 `WeakKeyException`。

---

### Batch 6：Gateway 限流与链路追踪（F32~F34）

**F32 限流机制统一（D9）**
- 文件：`gateway/.../config/SentinelFlowFilter.java`、`SentinelGatewayConfig.java`、`SentinelConstants.java`、`gateway/src/main/resources/application.yml:175-196`
- 改法：
  - 以 `SentinelFlowFilter` 的 `SphU.entry()` + `FlowRuleManager` 为唯一生效机制；资源名统一为 `sensitive-api`（QPS 10）与 `normal-api`（QPS 60）；
  - `SentinelGatewayConfig` 改为注册 `com.alibaba.csp.sentinel.slots.block.flow.FlowRule`（`FlowRuleManager.loadRules(...)`），资源名与 `SentinelConstants` 完全一致；删除 `GatewayFlowRule`/`GatewayRuleManager` 兜底逻辑；
  - `application.yml` 的 Nacos `sentinel-flow-rules` 保留并核对 `resource` 为 `sensitive-api`/`normal-api`；删除仅「兼容保留」的 `gw-flow`/`gw-api-group` 数据源（避免 Dashboard 误导）；
  - `SentinelBlockHandlerConfig` 的限流响应改用 `SentinelConstants.BLOCK_RESPONSE`（`code:4002, data:null`，HTTP 200）。

**F33 Filter 顺序与 TraceId**
- 文件：`SentinelFlowFilter.java`、`TraceIdFilter.java`、`JwtAuthGatewayFilter.java`
- 改法：
  - `TraceIdFilter.getOrder()` 保持 `-3`；
  - `SentinelFlowFilter.getOrder()` 由 `Ordered.HIGHEST_PRECEDENCE` 改为 `-2`；
  - `JwtAuthGatewayFilter.getOrder()` 保持 `-1`；
  - 更新 `TraceIdFilter.java:22-23` 注释为实际顺序；限流日志现在带 `traceId`。
- 验证：`SentinelFlowFilter` 单元测试验证 order 与限流响应码。

**F34 日志配置收敛**
- 文件：`gateway/src/main/resources/application.yml`、`gateway/src/main/resources/logback-spring.xml`
- 改法：`reactor.netty.http.client` 由 TRACE 改 INFO、`org.springframework.cloud.gateway` 由 DEBUG 改 INFO、Zipkin 采样概率生产 profile 改 `0.1`（dev 保持 1.0）；`logback-spring.xml` 补 FILE appender 与 `logs/gateway.log` 滚动策略（与 core-service 一致）。

---

### Batch 7：im-connector 工程质量（F35~F38）

**F35 图片目录解析单一来源**
- 新建 `im-connector/.../config/ImageStoragePathResolver.java`（`@Component`），提供 `resolveImageDir()`；
- `UploadController.java`、`ImageServingController.java`、`StaticResourceConfig.java` 三处改为注入该 Bean（或删除 `StaticResourceConfig` 中已无用的 `imageDir` 与错误注释，仅保留类说明「已迁移至 ImageServingController」）；
- 保留路径穿越防护（`normalize().startsWith(imageDir)`）。

**F36 `UserSigService.deflate()` 改为流式完整压缩**
- 文件：`im-connector/.../service/UserSigService.java`
- 改法：用 `ByteArrayOutputStream` + `DeflaterOutputStream`（默认含 zlib 头）替代单次 `deflate(buf)` 4096 字节缓冲，`close()` 后取字节数组；保持 `+→*, /→-, =→_` 转义不变；`UserSigServiceTest` 14 条全部保持通过并补长 userId 压缩完整性断言。

**F37 健康检查统一**
- 文件：`core-service/.../controller/HealthController.java`
- 改法：`data.status` 由 `"UP"` 改为 `"healthy"`，与 admin/im 一致；`CoreServiceE2ETest.healthCheck_shouldReturnHealthy()` 保持通过。

**F38 DTO 注释同步**
- 文件：`common/.../model/dto/auth/RefreshRequest.java:12-13`、`CreateOrderRequest.java:13` 等所有写「反序列化默认驼峰 / SnakeCaseForBoth」的注释
- 改法：统一改为「`JacksonConfig` 已配置 SNAKE_CASE 双向，显式 `@JsonProperty` 仅用于兼容 camelCase 字段」。

---

### Batch 8：前端交互细节（F39~F48）

| 编号 | 文件与行号 | 改法 |
|---|---|---|
| F39 | `pages/chat/detail.vue:399-422` | 抽出 `registerMessageListener()`，在 `onLoad` 与 `onShow` 双入口调用；内部用 `isReady` 守卫，未就绪时由 `utils/im.js` 的 ready 回调补注册，避免重复注册 |
| F40 | `pages/chat/list.vue` `onMounted` | 注册时保存 handler 引用，`onUnmounted` 调 `tim.off(TIM.EVENT.CONVERSATION_LIST_UPDATED, handler)`；未就绪时同样走 ready 补注册 |
| F41 | `pages/report/detail.vue:232` | `previewEvidence(index)` 改为 `current: urls[index]`（URL 字符串），与 `ProductSwiper.vue` 一致 |
| F42 | `utils/im.js` | `LOG_LEVEL` 按环境决定（dev=0，prod=2/ERROR）；`SDKAppID` 由后端 `ImController` 下发或从 `getUserSig()` 响应读取，移除 `1600145841` 占位值；校验 `sdkAppId` 缺失时明确报错 |
| F43 | `utils/cos.js:196-235` | `uploadToServer()` 不再硬编码 `http://localhost:3000`：直接返回相对路径 `body.data.url`，由统一 `resolveImageUrl()` 在展示时解析；检查所有写入 DB 的图片路径均经 `resolveImageUrl()` 处理 |
| F44 | `pages/about/index.vue` | 技术栈文案改为 Java 17 + Spring Boot 3 / Spring Cloud + MySQL + Redis + MyBatis + 腾讯云 IM/COS |
| F45 | `api/index.js`、`App.vue`、`pages.json` | 挂载错误页：网络异常 `code>=6000` 或网络不通时提供跳转 `pages/error/network` 的入口；`pages.json` 未匹配路由兜底跳转 `pages/error/not-found` |
| F46 | `pages/admin/tickets.vue` `handleResolve()` | 裁决弹窗增加 `penalty` 选项（`none`/`deduct_credit`/`ban`），提交体补 `penalty` 字段，与 Java `ResolveTicketRequest` 对齐 |
| F47 | `pages/notification/index.vue` | 未读角标以 `unreadCount()` 接口为准；`loadMore()` 用 `result.total` 且 `total` 缺失时按当前页条数兜底 |
| F48 | `api/index.js` `callRefreshAPI()` | 刷新成功后同步更新 Pinia `userStore`（若已初始化），与 `store/user.js:initAuth` 的兜底形成双保险 |

---

### Batch 9：测试、CI、文档与生产登录补全（F49~F53）

**F49 Java 滞后测试修复 + F50 盲区补充**
- `CoreServiceE2ETest.java`：`setUp()` mock 改为 Redisson `DistributedLocker` 路径；`healthCheck` 对齐 `"healthy"`；`productLifecycle_delete`/`productDetail_notFound` 404 断言改 HTTP 200 + `body.code=2001/2002`；`orderLifecycle_markAsMet` 改期待 `met_pending`；`orderLifecycle_confirm` 补双方确认步骤后再 `/confirm`。
- `OrderServiceTest.java`：`markAsMet_success_shouldUpdateStatus` 改期待 `met_pending`；所有 `getTradeThreshold()` mock 由 60 改 30；补双向面交与通知对象用例（见 Batch 1）。
- `ProductServiceTest.java`：`detail_active_shouldReturnFullDetail` 去掉 `result.get("product")` 包裹断言，按扁平 Map 断言。
- `GlobalBlockHandlerTest.java`：断言改 `4002`、`6999`、含 `data` 字段。
- `JwtUtilTest.java:88-97`：改用 access key 验证 refresh token 应失败，名实一致。
- `JwtAuthGatewayFilterTest.java:175-187`：用例名与断言统一（`shouldReturn1002WhenEmptyBearer`）。
- `SeataIntegrationTest.java`：三条 `@Disabled` 流程改为 `@EnabledIfEnvironmentVariable(named = "SEATA_ENABLED", matches = "true")` 或补 `@MybatisTest` 本地事务对照，并在注释说明启用条件。
- 补齐盲区单测：`CosServiceTest`、`TencentImServiceTest`、`UploadControllerTest`、`ImageServingControllerTest`（含路径穿越防护）、`InternalImControllerTest`、两个 `InternalAuthInterceptorTest`、`core/admin JwtAuthFilterTest`、`AdminExceptionHandlerTest`、`SentinelOriginConfigTest`、`ReportNotificationConsumerTest`。

**F51 CI 改造**
- 文件：`.github/workflows/ci.yml`
- 改法：
  - `backend-test` job 改为 Java Maven：保留 MySQL 8.0 service，新增 `actions/setup-java@v4`（Java 17, Maven, cache `server-java/pom.xml`），执行 `mvn -q -pl common install -DskipTests` 后 `mvn -q test`（按模块测试）；移除 Node 安装与 `vitest` 步骤；
  - `lint` job 移除 `cd server && npm ci` 与 `Server ESLint`，仅保留 `Miniprogram ESLint` 且**去掉 `|| true`**；
  - `frontend-test`、`build` 保留。
- 验证：CI 全绿；故意在 Java 引入编译错误时 `backend-test` 必失败。

**F52 文档与规范同步**
- `.cursorrules:66-67`：`miniprogram/styles/tokens.scss`、`miniprogram/pages.json` → `miniprogram/src/styles/tokens.scss`、`miniprogram/src/pages.json`；并补充「Java 后端为唯一基准」口径。
- `CLAUDE.md`：Phase 12 等进度表述更新为实际状态；明确 Node 后端不再维护。
- `docs/双后端切换说明.md`：改为「Java 后端接入说明」（删除 Node 切换段落与过时端口）。
- `server-java/README.md`：进度表与 9 服务 + 本地 MySQL 对齐；`docs/tech-debt.md` 逐项标注已修复/待处理。

**F53 `WeChatService` 生产登录实现**
- 文件：`core-service/.../service/WeChatService.java`
- 改法：注入 `wx.appid`/`wx.secret`（环境变量 `WX_APPID`/`WX_SECRET`），生产环境实现 `code2Session`（`https://api.weixin.qq.com/sns/jscode2session`）与手机号获取（`getPhoneNumber` 接口），失败抛 `WECHAT_API_FAILED(6003)` 并记录脱敏日志；保留 dev/test 的 `mock_` 分支供本地联调。
- 前置条件：boss 提供真实小程序凭证；无凭证时本条可先完成代码与 mock 单测，生产联调待凭证到位。

---

## 3. 执行顺序与验收门槛

| 批次 | 内容 | 依赖 | 验收命令 / 标志 |
|---|---|---|---|
| B0 | 公共契约与错误响应 | — | `mvn -pl common test` + `mvn -pl gateway test` |
| B1 | 订单状态机与面交 | B0 | `mvn -pl core-service test`（含新增 10 条用例） |
| B2 | 分页/排序/视觉 | B1 | 小程序真机：首页/订单/评价加载 >20 条、价格排序生效 |
| B3 | 错误码文案与 test-api.py | B0 | `python test-api.py` 全通过 |
| B4 | 举报/处罚/通知链路 | B0,B1 | `mvn -pl core-service,admin-service,im-connector test` + 开启 MQ 联调无重复通知 |
| B5 | 安全加固 | B0 | `CosServiceTest`、`InternalAuthInterceptorTest` + prod 启动校验 |
| B6 | Gateway 限流与 TraceId | B0 | 压测触发限流返回 `code:4002` 且日志带 traceId |
| B7 | im-connector 工程质量 | B0 | `mvn -pl im-connector test`（14 条 UserSig 全过） |
| B8 | 前端交互细节 | B2,B3 | 小程序编译通过 + 真机逐项回归 |
| B9 | 测试/CI/文档/生产登录 | 全部 | `mvn test` + GitHub Actions 全绿 |

---

## 4. 严格约束（执行时不得违反）

1. **不修改 `server/` 下任何文件**；不把 Node 契约作为回退或兼容目标。
2. **不改动 `ErrorCode` 36 个枚举的码值与文案**（D4）；不新增 `SELECT *`；不写空 catch；Java 禁用 JPA/Hibernate；前端禁用 React/Tailwind/DOM 写法。
3. **每批改完后同步更新对应 `.workbuddy/memory/codebase/*.md` 笔记与 `code-map.md` 缺陷状态**，保持索引与源码一致。
4. **不擅自改动 `seata.enabled` / `rocketmq.enabled` 默认值**（D7）；生产是否开启由 boss 决定。
5. **涉及生产密钥/凭证的改动（F29/F30/F53）先完成代码与单测，真实凭证与联调待 boss 提供后再执行。**
6. 如执行中发现本方案与源码事实不符，**先停下向 boss 报告并修订方案，不自行改方向**。

---

## 5. 待 boss 确认的关键决策点

1. 是否认可 **D1（业务错误统一 HTTP 200）**、**D2（前端三处改偏移分页）**、**D5（限流码 4002 / 降级码 6999）**？
2. **D6（站内通知同步写库为唯一权威，MQ 消费者不再写站内）** 是否接受？
3. **D8（接入腾讯云 STS SDK）** 与 **F30（prod 空 `internal.token` 启动即失败）** 是否现在执行，还是等凭证到位后单独排期？
4. **F53（生产微信登录）** 是否需要纳入本轮，或等 `WX_APPID/WX_SECRET` 到位后单独执行？
5. 批次顺序是否按 B0→B9 逐批验收推进，还是允许并行推进无依赖批次？

> boss 确认后回一句「按方案执行」即可开始 B0；若需调整某几条，直接指出编号。
