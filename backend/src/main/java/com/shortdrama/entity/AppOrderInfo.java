package com.shortdrama.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableId;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;

import lombok.Data;

@Data
@TableName("app_order_info")
public class AppOrderInfo {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String orderNo;
    private Long userId;
    private String orderChannel;
    private String orderType;
    private BigDecimal orderAmount;
    private String currency;
    private Long coinAmount;
    private Integer orderStatus;
    private Boolean refundStatus;
    private Boolean unsubscriptionStatus;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
