package com.shortdrama.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

@Data
@TableName("ai_conversation")
public class AiConversation {
    @TableId(type = IdType.INPUT) // 由前端/业务传入的会话 ID（如 conv-1766...），不是数据库自增
    private String id;
    private Long userId;
    private String title;
    private String summary; // 超过 20 条后的早期对话压缩摘要（Summary Compacting）
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
