package com.shortdrama.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.shortdrama.dto.ChannelRevenueStats;
import com.shortdrama.entity.AppOrderInfo;
import java.util.List;

@Mapper
public interface AppOrderInfoMapper extends BaseMapper<AppOrderInfo> {
    @Select("""
            SELECT
                order_channel AS orderChannel,
                COUNT(*) AS totalOrders,
                COALESCE(SUM(order_amount), 0) AS totalRevenue,
                SUM(CASE WHEN refund_status = 1 THEN 1 ELSE 0 END) AS refundedOrders
            FROM app_order_info
            WHERE order_status = 1
            GROUP BY order_channel
            ORDER BY totalRevenue DESC
            """)
    List<ChannelRevenueStats> selectChannelRevenueStats();
}
