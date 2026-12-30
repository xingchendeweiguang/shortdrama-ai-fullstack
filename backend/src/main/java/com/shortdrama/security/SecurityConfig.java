package com.shortdrama.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import jakarta.servlet.DispatcherType;

/**
 * Spring Security 全局安全门卫配置
 * 请求流转：HTTP 请求 -> JwtAuthFilter（验签 JWT 贴通行证）-> 本配置校验角色与放行规则 -> Controller
 */
@Configuration
public class SecurityConfig {

        @Autowired
        private JwtAuthFilter jwtAuthFilter;

        @Autowired
        private McpApiKeyFilter mcpApiKeyFilter;

        @Bean
        public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
                return http
                                // 前后端分离走 JWT，无需 Session Cookie 防护，关闭 CSRF
                                .csrf(csrf -> csrf.disable())
                                // 无状态模式：不创建 Session，每次请求都重新走 JwtAuthFilter 验签
                                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                                .authorizeHttpRequests(auth -> auth
                                                // 放行 Tomcat 内部异步流收尾派发（防 AI SSE Flux 吐完字后关流被拦截导致按钮卡死）
                                                .dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll()
                                                // 仅 ADMIN 管理员可调用的高危写操作 / 知识库初始化接口
                                                .requestMatchers("/drama/create", "/refund_ticket/*/approve",
                                                                "/refund_ticket/*/reject", "/order/*/refund",
                                                                "/ai/rag/init", "/ai/rag/init-sop",
                                                                "/ai/rag/eval-compare")
                                                .hasRole("ADMIN")
                                                .requestMatchers("/mcp").hasRole("MCP_CLIENT")
                                                // 免登录白名单：登录注册 & Swagger 文档
                                                .requestMatchers("/auth/login", "/auth/register", "/swagger-ui/**",
                                                                "/swagger-ui.html",
                                                                "/v3/api-docs/**")

                                                .permitAll()
                                                // 其余所有接口（含 /ai/chat/stream 等）一律必须登录并携带有效 JWT
                                                .anyRequest().authenticated())
                                // 把自定义 JWT 验签过滤器挂在默认用户名密码过滤器之前
                                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
                                .addFilterBefore(mcpApiKeyFilter, JwtAuthFilter.class)
                                .build();
        }
}