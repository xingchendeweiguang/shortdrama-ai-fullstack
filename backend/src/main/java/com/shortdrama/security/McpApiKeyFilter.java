package com.shortdrama.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequestWrapper;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class McpApiKeyFilter extends OncePerRequestFilter {

    @Value("${shortdrama.mcp.api-key}") // ① 从 application.yml 注入专属密钥【核心必掌握：绝不硬编码进代码】
    private String expectedApiKey;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        // ② 路径锁死：只对 /mcp 端点生效！拿这把 Key 去敲其他任何后台接口一律不贴通行证
        if ("/mcp".equals(request.getRequestURI())) {
            System.out.println("=== [MCP雷达] " + request.getMethod() + " /mcp | hasKey="
                    + (request.getHeader("X-MCP-API-Key") != null) + " ===");
            String apiKey = request.getHeader("X-MCP-API-Key"); // ③ 读取外部 MCP 客户端请求头里的专属密钥
            if (apiKey != null && MessageDigest.isEqual( // ④ 恒定时间比对防时序攻击【了解就行，安全加分项】
                    apiKey.getBytes(StandardCharsets.UTF_8),
                    expectedApiKey.getBytes(StandardCharsets.UTF_8))) {
                // ⑤ 只发专属受限角色 ROLE_MCP_CLIENT（绝不发 ROLE_ADMIN！彻底锁死爆炸半径）
                var auth = new UsernamePasswordAuthenticationToken(
                        "mcp-client",
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_MCP_CLIENT")));
                SecurityContextHolder.getContext().setAuthentication(auth);

                if ("POST".equalsIgnoreCase(request.getMethod())) {
                    // ① 一次性把请求体读成字节数组缓存下来（后面放行要靠它重放）
                    byte[] bodyBytes = request.getInputStream().readAllBytes();
                    try {
                        JsonNode root = objectMapper.readTree(bodyBytes);
                        // ② 如果撞上新版客户端的 server/discover 探测，直接按 JSON-RPC 2.0 规范回 -32601，触发客户端降级回退
                        // initialize
                        if ("server/discover".equals(root.path("method").asText())) {
                            System.out.println("=== [MCP垫片] 拦截 server/discover -> 返回标准 JSON-RPC -32601 引导降级 ===");
                            response.setStatus(HttpServletResponse.SC_OK);
                            response.setContentType("application/json;charset=UTF-8");
                            Map<String, Object> errResp = new LinkedHashMap<>();
                            errResp.put("jsonrpc", "2.0");
                            errResp.put("id", root.get("id")); // 原样透传 id（可能是数字或字符串）
                            errResp.put("error",
                                    Map.of("code", -32601, "message", "Method not found: server/discover"));
                            response.getWriter().write(objectMapper.writeValueAsString(errResp));
                            return; // 短路结束，不再放行给有 Bug 的 WebMvcStatelessServerTransport
                        }
                    } catch (Exception ignored) {
                        // 万一请求体不是合法 JSON，吞掉解析异常，照常交给下游按原逻辑处理
                    }
                    // ③ 非 server/discover（如 initialize / tools/list /
                    // tools/call）：用包装器把缓存的字节流重新塞回去再放行！
                    filterChain.doFilter(new CachedBodyRequestWrapper(request, bodyBytes), response);
                    return;
                }
            }
        }
        filterChain.doFilter(request, response); // ⑥ 放行给下一道过滤器/门卫规则校验
    }

    private static class CachedBodyRequestWrapper extends HttpServletRequestWrapper {
        private final byte[] cachedBody;

        CachedBodyRequestWrapper(HttpServletRequest request, byte[] cachedBody) {
            super(request);
            this.cachedBody = cachedBody;
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream bais = new ByteArrayInputStream(cachedBody);
            return new ServletInputStream() {
                @Override
                public int read() {
                    return bais.read();
                }

                @Override
                public boolean isFinished() {
                    return bais.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener listener) {
                }
            };
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
        }
    }
}
