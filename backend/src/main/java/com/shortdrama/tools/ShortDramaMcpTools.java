package com.shortdrama.tools;

import java.util.List;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.shortdrama.dto.ChannelRevenueStats;
import com.shortdrama.entity.AppDrama;
import com.shortdrama.entity.AppOrderInfo;
import com.shortdrama.entity.AppUsers;
import com.shortdrama.mapper.AppDramaMapper;
import com.shortdrama.mapper.AppOrderInfoMapper;
import com.shortdrama.mapper.AppUsersMapper;
import com.shortdrama.service.RagService;

@Component
public class ShortDramaMcpTools {

    private final AppUsersMapper appUsersMapper;
    private final AppOrderInfoMapper appOrderInfoMapper;
    private final AppDramaMapper appDramaMapper;
    private final RagService ragService;

    public ShortDramaMcpTools(AppUsersMapper appUsersMapper,
            AppOrderInfoMapper appOrderInfoMapper, AppDramaMapper appDramaMapper, RagService ragService) {
        this.appUsersMapper = appUsersMapper;
        this.appOrderInfoMapper = appOrderInfoMapper;
        this.appDramaMapper = appDramaMapper;
        this.ragService = ragService;
    }

    // ==================== Tool 5：各支付渠道营收与退款率 BI 复盘（公司机密：仅 ADMIN 可查；SQL GROUP BY
    // 聚合下推防 OOM） ====================
    @Tool(description = "统计各出海支付渠道（如 apple_pay、google_pay、stripe、paypal）的已支付订单数、总营收金额、已退款单数及退款率，用于运营数据分析与复盘")
    public String getChannelRevenueStats() {
        try {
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

    // ==================== Tool 2：模糊搜短剧列表（公开剧目数据，登录后均可查） ====================
    @Tool(description = "根据中英文剧名关键字模糊搜索短剧列表，返回匹配的剧名、分类、总集数")
    public String searchDramaByKeyword(
            @ToolParam(required = false, description = "短剧标题关键字（中文或英文）,例如：霸总、Billionaire") String keyword) {
        try {
            System.out.println("=== [Tool2 被调用]  keyword= " + keyword + " ===");
            List<AppDrama> dramaResult;
            if (keyword == null || keyword.isBlank()) {
                dramaResult = appDramaMapper.selectList(null);
            } else {
                dramaResult = appDramaMapper.selectList(
                        new LambdaQueryWrapper<AppDrama>()
                                .like(AppDrama::getTitle, keyword)
                                .or()
                                .like(AppDrama::getChineseTitle, keyword));
            }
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

    @Tool(description = "检索 ShortDrama 公开运营规范、支付错误码排查指南与播放故障指南")
    public String searchPublicSop(@ToolParam(description = "要查询的业务问题或错误码") String query) {
        try {
            if (query == null || query.isBlank()) {
                return "请提供要检索的问题或错误码。";
            }
            List<String> docs = ragService.rerankSearch(query.trim(), false, 3);
            if (docs.isEmpty())
                return "未检索到相关公开运营规范。";
            return String.join("\n---\n", docs);
        } catch (Exception err) {
            return "系统暂时异常，检索运营规范失败，请稍后重试。";
        }
    }
}
