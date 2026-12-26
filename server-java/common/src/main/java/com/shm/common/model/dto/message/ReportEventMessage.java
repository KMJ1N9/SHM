package com.shm.common.model.dto.message;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * 举报事件消息（发送到 RocketMQ Topic: shm-report-event）
 *
 * <p>由 ReportService.notifyAdmins() / ReportAdminService.pushImMessage() /
 * ProductAdminService.pushImMessage() 发布，ImPushReportConsumer 和
 * ReportNotificationConsumer 分别消费。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReportEventMessage implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 新举报提交 */
    public static final String ACTION_NEW_REPORT = "NEW_REPORT";
    /** 举报工单裁决完成 */
    public static final String ACTION_REPORT_RESOLVED = "REPORT_RESOLVED";
    /** 管理员下架商品 */
    public static final String ACTION_PRODUCT_OFF_SHELF = "PRODUCT_OFF_SHELF";

    /** 举报/工单 ID（商品下架事件为 null） */
    private Long reportId;

    /** 举报人 ID */
    private Long reporterId;

    /** 被举报人 ID */
    private Long reportedUserId;

    /** 动作: NEW_REPORT / REPORT_RESOLVED / PRODUCT_OFF_SHELF */
    private String action;

    /** 消息标题 */
    private String title;

    /** 消息内容 */
    private String content;

    /** 通知目标用户 ID 列表（IM UserID 字符串） */
    private List<String> targetUids;

    /** 事件时间戳（毫秒） */
    private Long timestamp;
}
