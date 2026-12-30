package com.shortdrama.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

@Data
@TableName("app_drama")
public class AppDrama {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String title;
    private String chineseTitle;
    private String category;
    private String description;
    private String coverUrl;
    private Integer totalEpisodes;
    private Integer weight;
    private Boolean enable;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

}
