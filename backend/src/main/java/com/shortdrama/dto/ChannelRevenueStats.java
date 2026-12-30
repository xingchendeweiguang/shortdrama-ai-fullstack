package com.shortdrama.dto;

import java.math.BigDecimal;

import lombok.Data;

@Data
public class ChannelRevenueStats {
    private String orderChannel;

    private Long totalOrders;

    private BigDecimal totalRevenue;

    private Long refundedOrders;
}
