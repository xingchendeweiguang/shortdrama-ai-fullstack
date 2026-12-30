package com.shortdrama.service;

import java.util.List;
import java.util.Objects;

import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.shortdrama.mapper.AiConversationMapper;
import com.shortdrama.mapper.AiChatMessageMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.shortdrama.entity.AiChatMessage;
import com.shortdrama.exception.BusinessException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.UserMessage;
import com.shortdrama.entity.AiConversation;

@Service
public class MySqlChatMemoryService implements ChatMemory {

    @Autowired
    private AiChatMessageMapper aiChatMessageMapper;

    @Autowired
    private AiConversationMapper aiConversationMapper;

    @Override
    public List<Message> get(String conversationId) {
        if (conversationId == null) {
            throw new BusinessException(404, "缺少对应用户");
        }
        List<AiChatMessage> chatMessageResult = aiChatMessageMapper.selectList(
                new LambdaQueryWrapper<AiChatMessage>().eq(AiChatMessage::getConversationId, conversationId)
                        .orderByDesc(AiChatMessage::getId).last("LIMIT 20"));
        Collections.reverse(chatMessageResult);
        List<Message> result = new ArrayList<>();
        for (AiChatMessage rows : chatMessageResult) {
            if ("USER".equals(rows.getRole())) {
                result.add(new UserMessage(rows.getContent()));
            } else {
                result.add(new AssistantMessage(rows.getContent()));
            }
        }

        return result;
    }

    @Override
    public void add(String conversationId, List<Message> messages) {
        if (conversationId == null) {
            throw new BusinessException(404, "缺少对应用户");
        }

        for (Message msg : messages) {
            if (msg.getMessageType() == MessageType.SYSTEM || msg.getText() == null) {
                continue;
            }
            AiChatMessage newChat = new AiChatMessage();
            newChat.setConversationId(conversationId);
            newChat.setRole(msg.getMessageType().name());
            newChat.setContent(msg.getText());
            aiChatMessageMapper.insert(newChat);
        }

    }

    @Override
    public void clear(String conversationId) {
        aiChatMessageMapper
                .delete(new LambdaQueryWrapper<AiChatMessage>().eq(AiChatMessage::getConversationId, conversationId));
    }

    public void ensureConversation(String conversationId, Long userId, String firstMessage) {
        AiConversation result = aiConversationMapper
                .selectById(conversationId);
        if (result == null) {
            AiConversation newChatConversation = new AiConversation();
            String clean = firstMessage.trim().replaceAll("\\s+", " ");
            String title = clean.length() > 20 ? clean.substring(0, 20) + "..." : clean;
            newChatConversation.setTitle(title);
            newChatConversation.setUserId(userId);
            newChatConversation.setId(conversationId);
            aiConversationMapper.insert(newChatConversation);
        } else {
            if (Objects.equals(result.getUserId(), userId)) {
                result.setUpdatedAt(LocalDateTime.now());
                aiConversationMapper.updateById(result);
            } else {
                throw new BusinessException(403, "无权访问该会话");
            }
        }
    }

    public List<AiConversation> listConversations(Long userId) {
        List<AiConversation> result = aiConversationMapper
                .selectList(new LambdaQueryWrapper<AiConversation>().eq(AiConversation::getUserId, userId)
                        .orderByDesc(AiConversation::getUpdatedAt));
        return result;
    }

    @Transactional
    public void deleteConversation(String conversationId, Long userId) {
        AiConversation result = aiConversationMapper.selectById(conversationId);
        if (result == null)
            return;
        if (Objects.equals(userId, result.getUserId())) {
            aiConversationMapper.deleteById(conversationId);
            clear(conversationId);
        } else {
            throw new BusinessException(403, "无权删除该会话");
        }
    }

    public List<AiChatMessage> listMessages(String conversationId, Long userId, Long beforeId, int limit) {
        AiConversation result = aiConversationMapper.selectById(conversationId);
        if (result == null)
            return List.of();
        if (Objects.equals(userId, result.getUserId())) {
            List<AiChatMessage> chatMessageResult = aiChatMessageMapper.selectList(
                    new LambdaQueryWrapper<AiChatMessage>().eq(AiChatMessage::getConversationId,
                            conversationId)
                            .lt(beforeId != null, AiChatMessage::getId, beforeId)
                            .orderByDesc(AiChatMessage::getId).last("LIMIT " + limit));
            Collections.reverse(chatMessageResult);
            return chatMessageResult;
        } else {
            throw new BusinessException(403, "无权查看该会话历史");
        }

    }

    public String getSummary(String conversationId) {
        AiConversation conv = aiConversationMapper.selectById(conversationId);
        return conv != null ? conv.getSummary() : null;
    }

    public void updateSummary(String conversationId, String summary) {
        AiConversation conv = aiConversationMapper.selectById(conversationId);
        if (conv == null)
            return;
        conv.setSummary(summary);
        aiConversationMapper.updateById(conv);
    }

    public List<AiChatMessage> getOldMessagesForSummary(String conversationId) {
        List<AiChatMessage> allResult = aiChatMessageMapper.selectList(new LambdaQueryWrapper<AiChatMessage>()
                .eq(AiChatMessage::getConversationId, conversationId).orderByAsc(AiChatMessage::getId));
        if (allResult.size() <= 20) {
            return List.of();
        }

        return allResult.subList(0, allResult.size() - 20);
    }
}
