package com.shortdrama.mcp;

import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.shortdrama.tools.ShortDramaMcpTools;

@Configuration
public class McpServerConfig {
    @Bean
    public ToolCallbackProvider shortDramaMcpToolsProvider(ShortDramaMcpTools mcpTools) {
        return MethodToolCallbackProvider.builder()
                .toolObjects(mcpTools).build();
    }
}
