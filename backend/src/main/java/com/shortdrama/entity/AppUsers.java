package com.shortdrama.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableId;
import com.fasterxml.jackson.annotation.JsonIgnore;

import com.baomidou.mybatisplus.annotation.IdType;
import java.time.LocalDateTime;

import lombok.Data;

@Data
@TableName("app_users")
public class AppUsers {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String username;
    @JsonIgnore
    private String password;
    private String email;
    private String role;
    private Long balanceCoin;
    private Long balanceBonus;
    private String memberType;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

}
