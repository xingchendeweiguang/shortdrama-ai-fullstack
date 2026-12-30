package com.shortdrama.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import java.util.Collections;

@Service
public class RateLimitService {
    private final StringRedisTemplate stringRedisTemplate;
    private final DefaultRedisScript<Long> rateLimitScript;
    private static final String LUA_SCRIPT = """
            local key = KEYS[1]
            local limit = tonumber(ARGV[1])
            local window = tonumber(ARGV[2])
            local current = redis.call('get', key)
            if current and tonumber(current) >= limit then
                return 0
            end
            current = redis.call('incr', key)
            if tonumber(current) == 1 then
                redis.call('expire', key, window)
            end
            return 1
                        """;

    public RateLimitService(StringRedisTemplate stringRedisTemplate) {
        this.rateLimitScript = new DefaultRedisScript<>();
        this.rateLimitScript.setScriptText(LUA_SCRIPT);
        this.rateLimitScript.setResultType(Long.class);
        this.stringRedisTemplate = stringRedisTemplate;
    }

    public boolean isAllowed(String key, int maxCount, int windowSeconds) {
        try {
            Long result = stringRedisTemplate.execute(rateLimitScript, Collections.singletonList(key),
                    String.valueOf(maxCount), String.valueOf(windowSeconds));
            return Long.valueOf(1L).equals(result);
        } catch (Exception e) {
            System.err.println("Redis 限流异常，降级放行: " + e.getMessage());
            return true; // Fail-Open：Redis 故障时优先保障正常用户体验，避免全站 AI 不可用
        }
    }
}
