package com.shortdrama.demo;

import java.net.URI;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.HashMap;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

public class MiniAgentLoop {
    private static final String TOOLS_JSON = """
            [
              {
                "type": "function",
                "function": {
                  "name": "getOrderAmountUsd",
                  "description": "根据订单号查询该笔订单的美元金额",
                  "parameters": {
                    "type": "object",
                    "properties": {
                      "orderNo": { "type": "string", "description": "订单号，例如 ORD-1001" }
                    },
                    "required": ["orderNo"]
                  }
                }
              },
              {
                "type": "function",
                "function": {
                  "name": "usdToCny",
                  "description": "将美元金额按实时汇率换算为人民币金额",
                  "parameters": {
                    "type": "object",
                    "properties": {
                      "usd": { "type": "number", "description": "美元金额，例如 49.99" }
                    },
                    "required": ["usd"]
                  }
                }
              }
            ]
            """;

    private static String executeTool(String name, JsonNode args) {
        switch (name) {
            case "getOrderAmountUsd":
                String orderNo = args.path("orderNo").asText();
                return "ORD-1001".equals(orderNo) ? "49.99" : "未找到该订单";

            case "usdToCny":
                double usd = args.path("usd").asDouble();
                return String.format("%.2f", usd * 7.2);

            default:
                return "未知工具: " + name;
        }
    }

    public static void main(String[] args) throws Exception {

        String apiKey = System.getenv("DEEPSEEK_API_KEY");
        if (apiKey == null || apiKey.isBlank()) {
            System.out.println("未读到环境变量 DEEPSEEK_API_KEY");
            return;
        }

        List<Map<String, Object>> message = new ArrayList<>();
        message.add(Map.of("role", "user", "content", "帮我查一下订单 ORD-1001 付了多少美元，并换算成人民币是多少元？"));

        Map<String, Object> requesetBody = new HashMap<>();
        requesetBody.put("model", "deepseek-chat");
        requesetBody.put("temperature", 0.2);
        requesetBody.put("messages", message);

        ObjectMapper mapper = new ObjectMapper();
        List<?> tools = mapper.readValue(TOOLS_JSON, List.class);
        requesetBody.put("tools", tools);

        HttpClient client = HttpClient.newHttpClient();

        for (int step = 1; step <= 5; step++) {
            String requestJson = mapper.writeValueAsString(requesetBody);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.deepseek.com/chat/completions"))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey).POST(HttpRequest.BodyPublishers.ofString(requestJson))
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            String body = response.body();
            JsonNode root = mapper.readTree(body);
            int totalTokens = root.path("usage").path("total_tokens").asInt();
            JsonNode choice = root.path("choices").get(0);
            String finishReason = choice.path("finish_reason").asText();
            JsonNode assistantMsg = choice.path("message");
            System.out.println(
                    "\n=== Step " + step + " | finish_reason=" + finishReason + " | tokens=" + totalTokens + " ===");

            message.add(mapper.convertValue(assistantMsg, Map.class));

            if (!"tool_calls".equals(finishReason)) {
                System.out.println("【最终回答】" + assistantMsg.path("content").asText());
                break;
            }

            for (JsonNode toolCall : assistantMsg.path("tool_calls")) {
                String callId = toolCall.path("id").asText();
                String toolName = toolCall.path("function").path("name").asText();
                String argsStr = toolCall.path("function").path("arguments").asText();
                JsonNode toolArgs = mapper.readTree(argsStr);

                String toolResult = executeTool(toolName, toolArgs);
                System.out.println("  -> 本地执行工具: " + toolName + "(" + argsStr + ") => " + toolResult);

                message.add(Map.of("role", "tool", "tool_call_id", callId, "content", toolResult));
            }
        }
    }

}
