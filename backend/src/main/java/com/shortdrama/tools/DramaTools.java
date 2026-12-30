package com.shortdrama.tools;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import org.springframework.ai.chat.model.ToolContext;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.shortdrama.mapper.AppDramaMapper;
import com.shortdrama.mapper.AppOrderInfoMapper;
import com.shortdrama.mapper.AppUsersMapper;
import com.shortdrama.service.RefundTicketService;
import com.shortdrama.entity.AppUsers;
import com.shortdrama.exception.BusinessException;
import com.shortdrama.entity.AppDrama;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.shortdrama.entity.AppOrderInfo;
import com.shortdrama.entity.AppRefundTicket;
import com.shortdrama.dto.ChannelRevenueStats;

/**
 * AI Agent 可调用的业务工具集（Function Calling）
 * 注意：大模型绝不直连 MySQL，只输出 tool_calls 参数；真正查库与权限校验均在本地 JVM 本类中完成。
 */
@Component
public class DramaTools {
    @Autowired
    private AppUsersMapper appUsersMapper;

    @Autowired
    private AppOrderInfoMapper appOrderInfoMapper;

    @Autowired
    private AppDramaMapper appDramaMapper;

    @Autowired
    private RefundTicketService refundTicketService;

    private final JdbcTemplate ragJdbcTemplate;

    public DramaTools(@Qualifier("ragJdbcTemplate") JdbcTemplate ragJdbcTemplate) {
        this.ragJdbcTemplate = ragJdbcTemplate;
    }

    // ==================== Tool 1：查用户钱包与历史订单（隐私数据：仅本人或 ADMIN 可查）
    // ====================
    @Tool(description = "根据用户ID查询该用户的钱包余额(正价金币、赠送金币、会员类型)及历史订单列表")
    public String getUserWalletAndOrders(@ToolParam(description = "用户ID,正整数,例如1") Long userId,
            ToolContext toolContext) {
        try {
            if (userId == null || userId <= 0) {
                return "用户 ID 无效，请提供正确的正整数用户 ID。";
            }
            if (!hasUserPermission(userId, toolContext)) {
                return "权限不足：普通用户仅支持查询自己的钱包与订单，无法查看他人隐私。";
            }

            System.out.println("=== [Tool1 被调用] userId = " + userId + " ===");
            AppUsers userInfo = appUsersMapper.selectById(userId);
            if (userInfo == null) {
                return "未找到ID为" + userId + "的用户";
            }
            List<AppOrderInfo> orderInfo = appOrderInfoMapper
                    .selectList(new LambdaQueryWrapper<AppOrderInfo>().eq(AppOrderInfo::getUserId, userId));

            String username = userInfo.getUsername();
            Long balanceCoin = userInfo.getBalanceCoin();
            Long balanceBonus = userInfo.getBalanceBonus();
            String memberType = userInfo.getMemberType();

            StringBuilder sb = new StringBuilder();
            sb.append("用户名:").append(username).append("的用户钱包的余额为").append(balanceCoin).append("正价币,")
                    .append(balanceBonus)
                    .append("赠送币，会员类型为").append(memberType).append("，其订单信息如下：\n");

            if (orderInfo.isEmpty()) {
                sb.append("暂无历史订单。");
            } else {
                for (AppOrderInfo item : orderInfo) {
                    sb.append(String.format(
                            "- 订单号：%s | 类型：%s | 金额：%s %s | 金币：%d | 支付状态：%s | 已退款：%s | 已退订：%s\n",
                            item.getOrderNo(),
                            item.getOrderType(),
                            item.getOrderAmount(),
                            item.getCurrency(),
                            item.getCoinAmount(),
                            item.getOrderStatus(),
                            item.getRefundStatus(),
                            item.getUnsubscriptionStatus()));
                }

            }
            return sb.toString();
        } catch (Exception e) {
            return "系统暂时异常，查询用户余额失败，请稍后重试。";
        }
    }

    // ==================== Tool 2：模糊搜短剧列表（公开剧目数据，登录后均可查） ====================
    @Tool(description = "根据中英文剧名关键字模糊搜索短剧列表，返回匹配的剧名、分类、总集数")
    public String searchDramaByKeyword(@ToolParam(description = "短剧标题关键字（中文或英文）,例如：霸总、Billionaire") String keyword) {
        try {
            System.out.println("=== [Tool2 被调用]  keyword= " + keyword + " ===");
            List<AppDrama> dramaResult = appDramaMapper.selectList(
                    new LambdaQueryWrapper<AppDrama>()
                            .like(AppDrama::getTitle, keyword)
                            .or()
                            .like(AppDrama::getChineseTitle, keyword));
            if (dramaResult.isEmpty()) {
                return "未找到名称有" + keyword + "的剧";
            }

            StringBuilder sb = new StringBuilder("共找到 " + dramaResult.size() + " 部相关短剧：\n");
            for (AppDrama drama : dramaResult) {
                sb.append(String.format("- ID：%s | 英文名：%s | 中文名：%s | 分类：%s | 总集数：%s\n",
                        drama.getId(), drama.getTitle(), drama.getChineseTitle(),
                        drama.getCategory(), drama.getTotalEpisodes()));
            }
            return sb.toString();
        } catch (Exception e) {
            return "系统暂时异常，查询相关短剧失败，请稍后重试。";
        }

    }

    // ==================== Tool 3：创建待管理员审批退款工单（HITL 安全红线：绝不直接扣款）
    // ====================
    @Tool(description = "当用户申请退款时，为指定订单创建一条待管理员审批的退款工单（本工具绝不直接扣款，仅提交审批工单；超50美元将自动标记需风控复核）")
    public String createRefundTicket(@ToolParam(description = "要申请退款的订单号,，例如 ORD202612130001") String orderNo,
            @ToolParam(description = "用户申请退款的原因") String reason) {
        try {
            AppRefundTicket ticket = refundTicketService.createTicketOrder(orderNo, reason);
            String riskText = Boolean.TRUE.equals(ticket.getNeedRiskReview()) ? "是（超50美元需风控复核）" : "否";
            return String.format(
                    "已成功创建退款审批工单！工单号：%s | 关联订单：%s | 金额：%s %s | 风控复核：%s | 当前状态：%s（待管理员人工审批）",
                    ticket.getTicketNo(), ticket.getOrderNo(), ticket.getOrderAmount(),
                    ticket.getCurrency(), riskText, ticket.getStatus());

        } catch (BusinessException e) {
            // 业务明确报错（已退款/未支付/已有待审工单），直接把原话回喂大模型！
            return "创建退款工单失败：" + e.getMessage();
        } catch (Exception e) {
            // 未知系统异常绝不暴露底层堆栈，优雅降级
            return "系统暂时异常，创建退款工单失败，请稍后重试或转人工处理。";
        }

    }

    // ==================== Tool 4：查询退款工单审批进度（复用 RefundTicketService 动态查询）
    // ====================
    @Tool(description = "查询退款审批工单的当前状态与审批进度，可按订单号或用户ID筛选；都不传则查全部工单")
    public String queryRefundTickets(

            @ToolParam(required = false, description = "关联订单号，可选，例如 ORD202612130001") String orderNo,
            @ToolParam(required = false, description = "用户ID，可选，例如 2") Long userId, ToolContext toolContext) {
        try {
            if (!hasUserPermission(userId, toolContext)) {
                return "权限不足：普通用户仅支持查询自己退款审批订单，无法查看他人隐私。";
            }
            System.out.println("=== [Tool4 被调用] orderNo=" + orderNo + ", userId=" + userId + " ===");
            AppRefundTicket query = new AppRefundTicket();
            query.setOrderNo(orderNo);
            query.setUserId(userId);
            List<AppRefundTicket> result = refundTicketService.getRefundList(query);
            if (result.isEmpty()) {
                return "未查询到匹配的退款审批工单。";
            }
            StringBuilder sb = new StringBuilder("共找到 " + result.size() + " 条退款订单：\n");
            for (AppRefundTicket item : result) {
                sb.append(String.format(
                        "- 工单号：%s | 订单号：%s | 用户ID：%s | 金额：%s %s | 风控：%s | 状态：%s | 审批人：%s | 原因：%s\n",
                        item.getTicketNo(), item.getOrderNo(), item.getUserId(),
                        item.getOrderAmount(), item.getCurrency(), item.getNeedRiskReview(),
                        item.getStatus(), item.getReviewer(), item.getReason()));
            }
            return sb.toString();
        } catch (Exception e) {
            return "系统暂时异常，查询工单失败，请稍后重试。";
        }
    }

    // ==================== Tool 5：各支付渠道营收与退款率 BI 复盘（公司机密：仅 ADMIN 可查；SQL GROUP BY
    // 聚合下推防 OOM） ====================
    @Tool(description = "统计各出海支付渠道（如 apple_pay、google_pay、stripe、paypal）的已支付订单数、总营收金额、已退款单数及退款率，用于运营数据分析与复盘")
    public String getChannelRevenueStats(ToolContext toolContext) {
        try {
            if (!hasUserPermission(null, toolContext)) {
                return "权限不足，营收机密仅管理员可查";
            }
            List<ChannelRevenueStats> statsList = appOrderInfoMapper.selectChannelRevenueStats();

            if (statsList.isEmpty()) {
                return "暂无已支付订单数据。";
            }
            StringBuilder sb = new StringBuilder("各出海支付渠道营收与退款统计如下：\n");
            for (ChannelRevenueStats s : statsList) {
                double refundRate = s.getTotalOrders() == 0 ? 0.0 : s.getRefundedOrders() * 100.0 / s.getTotalOrders();
                sb.append(String.format(
                        "- 渠道：%s | 已付订单：%d 笔 | 总营收：$%s | 已退款：%d 笔 | 退款率：%.1f%%\n",
                        s.getOrderChannel(), s.getTotalOrders(), s.getTotalRevenue(), s.getRefundedOrders(),
                        refundRate));
            }
            return sb.toString();
        } catch (Exception e) {
            return "系统暂时异常，统计渠道营收失败，请稍后重试。";
        }
    }

    @Tool(description = "按分类名称精确查询该分类下的全部运营规范或全部支付错误码")
    public String getAllError(@ToolParam(description = "支付错误码、支付与充值、会员与订阅、退款审核、内部风控策略、内部财务与渠道") String category,
            ToolContext toolContext) {
        try {
            if (category == null) {
                return "请提供要查询的规范分类名称。";
            }

            boolean isAdmin = toolContext != null && Boolean.TRUE.equals(toolContext.getContext().get("isAdmin"));

            String sql = isAdmin ? "select content from vector_store where metadata->> 'category' = ?"
                    : "select content from vector_store where metadata->> 'category' = ? and metadata->> 'visibility' = 'PUBLIC'";

            StringBuilder sb = new StringBuilder("");
            List<String> result = ragJdbcTemplate.queryForList(sql, String.class, category.trim());
            System.out.println("=== [Tool6 被调用] category=" + category + " | isAdmin=" + isAdmin + " ===");
            if (result.isEmpty())
                return "未找到分类【" + category + "】下的公开规范（或您无权查看该分类）。";
            for (String items : result) {
                sb.append(items);
            }

            return sb.toString();

        } catch (Exception e) {
            return "系统暂时异常，查询全部错误码失败，请稍后重试。";
        }
    }

    // ==================== 内部公共鉴权方法（拆 ToolContext 秘密袋校验真实 JWT 身份）
    // ====================
    private boolean hasUserPermission(Long targetUserId, ToolContext toolContext) {
        if (toolContext == null || toolContext.getContext() == null) {
            return false;
        }
        boolean isAdmin = Boolean.TRUE.equals(toolContext.getContext().get("isAdmin"));
        if (isAdmin) {
            return true; // 管理员全放行
        }
        Long currentUserId = (Long) toolContext.getContext().get("userId");
        return Objects.equals(currentUserId, targetUserId); // 普通用户只能查自己；若 targetUserId 为 null（仅管理员可查）自动返回 false
    }
}
