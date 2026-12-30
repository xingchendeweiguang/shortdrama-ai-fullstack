package com.shortdrama.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.shortdrama.entity.AiConversation;

@Mapper
public interface AiConversationMapper extends BaseMapper<AiConversation> {
}
