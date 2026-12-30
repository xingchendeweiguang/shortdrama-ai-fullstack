package com.shortdrama.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;

@Data
@TableName("app_drama_serial")
public class AppDramaSerial {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long dramaId;
    private Integer serialNumber;
    private String title;
    private String serialUrl;
    private Integer videoSeconds;
    private Boolean isFree;
    private Integer priceCoin;
    private Long likes;
    private LocalDateTime createdAt;
}
