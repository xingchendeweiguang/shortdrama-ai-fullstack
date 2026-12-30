package com.shortdrama.service;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import java.util.ArrayList;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shortdrama.dto.CreateDramaRequest;
import com.fasterxml.jackson.core.type.TypeReference;
import com.shortdrama.mapper.AppDramaMapper;
import com.shortdrama.entity.AppDrama;

@Service
public class DramaService {
    private static final String DRAMA_LIST_KEY = "drama:list";

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AppDramaMapper appDramaMapper;

    public List<AppDrama> getDramaList() {
        try {
            String result = redisTemplate.opsForValue().get(DRAMA_LIST_KEY);
            if (result != null && !result.isEmpty()) {
                System.out.println("=== 命中 Redis 缓存 ===");
                return objectMapper.readValue(result, new TypeReference<List<AppDrama>>() {
                });
            }
            // 读取数据库
            List<AppDrama> list = appDramaMapper.selectList(null);
            String data = objectMapper.writeValueAsString(list);
            redisTemplate.opsForValue().set(DRAMA_LIST_KEY, data, 60, TimeUnit.SECONDS);
            return list;
        } catch (Exception e) {
            throw new RuntimeException("缓存读写失败", e);
        }
    }

    public void createDrama(CreateDramaRequest request) {
        AppDrama drama = new AppDrama();
        drama.setTitle(request.getTitle());
        drama.setTotalEpisodes(request.getEpisodeCount());
        drama.setEnable(true);
        appDramaMapper.insert(drama);
        redisTemplate.delete(DRAMA_LIST_KEY);
    }

    public AppDrama getDramaDetail(Long id) {
        if (id <= 0) {
            return null;
        }
        String key = "drama:detail:" + id;
        try {
            String cached = redisTemplate.opsForValue().get(key);
            if ("NULL".equals(cached)) {
                System.out.println("=== 命中空值缓存，拦截穿透 id=" + id + " ===");
                return null;
            }
            if (cached != null && !cached.isEmpty()) {
                System.out.println("=== 命中详情缓存 id=" + id + " ===");
                return objectMapper.readValue(cached, new TypeReference<AppDrama>() {
                });
            }
            synchronized (this) {
                cached = redisTemplate.opsForValue().get(key);
                if ("NULL".equals(cached))
                    return null;
                if (cached != null && !cached.isEmpty()) {
                    return objectMapper.readValue(cached, new TypeReference<AppDrama>() {
                    });
                }
                System.out.println("=== 未命中缓存，查询数据库 id=" + id + " ===");
                AppDrama drama = appDramaMapper.selectById(id);
                if (drama == null) {
                    redisTemplate.opsForValue().set(key, "NULL", 30, TimeUnit.SECONDS);
                    return null;
                }
                int ttl = 60 + new Random().nextInt(30);
                redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(drama), ttl, TimeUnit.SECONDS);
                return drama;
            }
        } catch (

        Exception e) {
            throw new RuntimeException("查询详情失败", e);
        }
    }

}