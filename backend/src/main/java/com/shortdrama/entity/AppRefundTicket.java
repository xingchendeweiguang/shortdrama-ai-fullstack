package com.shortdrama.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

@Data
@TableName("app_refund_ticket")
public class AppRefundTicket {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String ticketNo;
    private String orderNo;
    private Long userId;
    private BigDecimal orderAmount;
    private String currency;
    private String reason;
    private Boolean needRiskReview;
    private String status;
    private String reviewer;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
