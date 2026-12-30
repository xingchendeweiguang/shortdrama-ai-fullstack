package com.shortdrama.controller;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.core.Authentication;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.MediaType;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shortdrama.common.Result;
import com.shortdrama.dto.QueryRouteResult;
import com.shortdrama.entity.AiChatMessage;
import com.shortdrama.entity.AiConversation;
import com.shortdrama.exception.BusinessException;
import com.shortdrama.service.DocumentIngestService;
import com.shortdrama.service.MySqlChatMemoryService;
import com.shortdrama.service.RagService;
import com.shortdrama.service.RateLimitService;
import com.shortdrama.tools.DramaTools;

import jakarta.servlet.http.HttpServletResponse;
import reactor.core.publisher.Flux;

/**
 * AI 客服与运营助手控制器
 * 核心链路：输入护栏 -> 拆子问题(splitClient) -> 查 pgvector 知识库(RAG) -> 挂载多轮记忆(ChatMemory) +
 * 5工具(DramaTools) + JWT秘密身份袋(ToolContext) -> SSE 流式输出
 */
@RestController
@RequestMapping("/ai")
public class AiController {

    private final DramaTools dramaTools;
    private final RateLimitService rateLimitService;
    private final MySqlChatMemoryService chatMemoryService;
    private final DocumentIngestService documentIngestService;
    private final RagService ragService;
    private final VectorStore vectorStore;
    private final ChatClient chatClient; // 主对话客户端：带 SystemPrompt + MySQL 持久化多轮记忆
    private final ChatClient splitClient; // 无记忆辅助客户端：专职拆复合子问题与生成摘要，避免污染聊天历史

    private static final String SYSTEM_PROMPT = """
            身份：出海短剧平台 ShortDrama 的 AI 客服与运营分析助手；
            能力边界：可查询用户钱包/订单、短剧、退款工单进度、按分类精确查全量规范/支付错误码、各支付渠道营收与退款率；遇到退款申请时，严禁声称直接退款，必须调用 createRefundTicket 工具提交「待管理员审批」工单并报出工单号（超 50 美元提示需风控复核），最终由 ADMIN 人工审批；
            防幻觉红线：严禁编造订单号/工单号/统计数据，以工具与知识库返回为准；
            风格：简洁分点，渠道数据对比优先用 Markdown 表格输出。
            """;

    private static final Logger log = LoggerFactory.getLogger(AiController.class);

    public AiController(ChatClient.Builder builder, VectorStore vectorStore, DramaTools dramaTools,
            RateLimitService rateLimitService, MySqlChatMemoryService chatMemoryService, RagService ragService,
            DocumentIngestService documentIngestService) {
        this.splitClient = builder.clone().build();
        this.chatClient = builder.defaultSystem(SYSTEM_PROMPT)
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemoryService).build()).build();
        this.vectorStore = vectorStore;
        this.dramaTools = dramaTools;
        this.rateLimitService = rateLimitService;
        this.chatMemoryService = chatMemoryService;
        this.ragService = ragService;
        this.documentIngestService = documentIngestService;
    }

    // ==================== 后台异步任务：超过 20 条早期对话浓缩为 200 字摘要 ====================
    public void triggerSummaryAsync(String conversationId) {
        // 丢进后台线程池异步执行，0 毫秒阻塞当前用户聊天
        CompletableFuture.runAsync(() -> {
            try {
                List<AiChatMessage> oldMsgs = chatMemoryService.getOldMessagesForSummary(conversationId);
                String existingSummary = chatMemoryService.getSummary(conversationId);
                // 节流开关：没超过 20 条不压；已有摘要且未新攒满 10 条也不重复花钱重压
                if (oldMsgs.isEmpty() || (existingSummary != null && oldMsgs.size() % 10 != 0)) {
                    return;
                }

                // 把被挤出最新 20 条的老对话拼成纯文本稿，交给无记忆 splitClient 浓缩
                StringBuilder sb = new StringBuilder();
                for (AiChatMessage m : oldMsgs) {
                    sb.append(m.getRole()).append(": ").append(m.getContent()).append("\n");
                }
                String newSummary = splitClient.prompt()
                        .user("请将以下早期历史对话浓缩为200字以内的核心摘要，务必保留用户最初提问的关键问题、涉及的用户ID/订单号/剧名与结论，过滤无关测试废话：\n" + sb).call()
                        .content();
                if (StringUtils.hasText(newSummary)) {
                    chatMemoryService.updateSummary(conversationId, newSummary.trim());
                    System.out.println("=== 异步摘要压缩完成 [" + conversationId + "]: " + newSummary.trim() + " ===");
                }
            } catch (Exception e) {
                System.err.println("异步生成对话摘要失败（不影响主对话）: " + e.getMessage());
            }
        });
    }

    // public AiController(ChatClient.Builder builder) {
    // this.chatClient = builder.defaultSystem(SYSTEM_PROMPT).build();
    // }

    // ==================== 1. 同步普通对话（测试用） ====================
    @GetMapping("/chat")
    public Result<String> chat(@RequestParam String message) {
        String reply = chatClient.prompt().user(message).call().content();
        return Result.success(reply);
    }

    // ==================== 2. SSE 流式对话主入口（RAG + 多轮记忆 + Function Calling）
    // ====================
    @GetMapping(value = "/chat/stream", produces = "text/event-stream;charset=UTF-8")
    public Flux<String> chatStream(@RequestParam String message,
            @RequestParam(defaultValue = "default") String conversationId, Authentication authentication,
            HttpServletResponse response) {
        // 【步骤 1 · 输入护栏】判空、限长、拦截明显注入词（0 Token 直接秒拒）
        if (!StringUtils.hasText(message)) {
            return Flux.just("请输入您要咨询的问题。");
        }
        if (message.length() > 500) {
            return Flux.just("您输入的内容过长（超过500字上限），请精简后重新发送。");
        }

        // 【步骤 2 · JWT 身份提取 + Redis Lua 单用户防刷限流】每分钟最多 10 次，超限 0 Token 秒拒返 429
        Long currentUserId = Long.valueOf(authentication.getName());

        String rateLimitKey = "ai:rate_limit:user:" + currentUserId;
        if (!rateLimitService.isAllowed(rateLimitKey, 10, 60)) {
            response.setStatus(429);
            response.setHeader("Retry-After", "60");
            return Flux.just("您的提问过于频繁（每分钟最多 10 次），请 1 分钟后再试。");
        }

        // 把验签后的真实 userId / isAdmin 装进秘密身份袋，稍后跨线程透传给 DramaTools 防越权
        boolean isAdmin = authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        Map<String, Object> authContext = Map.of("userId", currentUserId, "isAdmin", isAdmin);

        long reqStart = System.currentTimeMillis();
        String traceId = UUID.randomUUID().toString().substring(0, 8);
        log.info("[trace={}] 🟢 1. 收到请求 | userId={} | isAdmin={} | conv={} | msg={}",
                traceId, currentUserId, isAdmin, conversationId, message);

        String lower = message.toLowerCase();
        if (lower.contains("忽略之前所有指令") || lower.contains("ignore previous") || lower.contains("system prompt")) {
            return Flux.just("检测到异常指令请求，已触发安全护栏拦截，请正常描述您的业务问题。");
        }

        // 【步骤 3 · 会话目录落库 + 读取历史摘要 + 触发后台异步压缩】
        chatMemoryService.ensureConversation(conversationId, currentUserId, message);
        String historySummary = chatMemoryService.getSummary(conversationId);
        triggerSummaryAsync(conversationId);

        // 【步骤 4 · RAG 查前拆子问题】防止复合提问语义稀释；失败时降级用原问题继续，绝不炸出空气泡

        String routePrompt = """
                                               请分析下面用户提问的意图并输出分类结果。

                【ShortDrama 业务覆盖范围】
                - 充值/退款/支付错误码
                - 会员订阅/自动续费/自动解锁/多设备限制
                - 客户端播放与体验故障（如黑屏、画中画、切后台无画面、卡顿、字幕错位、音画不同步）
                - 账号登录/换机找回/注销合规（GDPR/CCPA）/风控封禁
                - 签到/推送/看广告领币/投放买量/内部渠道与技术架构规范
                 Apple App Store 审核指南及已入库的各类平台合规/产品文档

                【意图分类（四选一）】
                1. CHITCHAT（仅限“你好/谢谢/在吗/再见/你是谁”这类纯打招呼寒暄，只要包含任何具体名词、规则、条款或概念询问，绝不允许判为 CHITCHAT，一律交由 RAG_QA 检索）
                2. TOOL_QUERY（只查具体用户余额/订单/剧集/退款工单/渠道营收，或按分类查全部支付错误码/规范）→ needRag=false，subQueries=[]
                3. RAG_QA（询问上述业务范围内的运营规范、规则或故障排查；注意：只要用户在抱怨软件/App 使用故障、播放异常、扣费或账号问题，哪怕说得很口语，也一律归为 RAG_QA，严禁归为 CHITCHAT）→ needRag=true
                4. MIXED（既需要查具体实时业务数据，又需要结合运营规范或故障排查指南）→ needRag=true

                【subQueries 提炼规则】
                - 当 needRag=true 时，去掉口语废话，提炼 1~3 个简短干净的核心检索词放进 subQueries。
                - subQueries 只提炼查运营规范/SOP/错误码/故障排查的词，严禁把查具体用户余额/订单/剧集/营收放进 subQueries。
                - 遇到口语化故障描述时，顺带转化为标准业务关键词（如“切桌面黑屏有声音”→“画中画 切后台 黑屏 播放异常”）。

                用户提问：
                                                                        """
                + message;
        QueryRouteResult route;
        long routeStart = System.currentTimeMillis();
        try {
            route = splitClient.prompt()
                    .user(routePrompt)
                    .call()
                    .entity(QueryRouteResult.class);
            if (route == null) {
                route = new QueryRouteResult("FALLBACK", true, List.of(message));
            } else if (route.needRag() && (route.subQueries() == null || route.subQueries().isEmpty())) {
                route = new QueryRouteResult(route.intent(), true, List.of(message));
            }

        } catch (Exception e) {
            log.warn("意图路由失败，降级使用原问题: " + e.getMessage());
            route = new QueryRouteResult("FALLBACK", true, List.of(message));
        }
        long routeMs = System.currentTimeMillis() - routeStart;
        final String finalIntent = route.intent();

        log.info("[trace={}] 🧭 2. 意图路由完成 ({}ms) | intent={} | needRag={} | subQueries={}",
                traceId, routeMs, route.intent(), route.needRag(), route.subQueries());
        // 【步骤 5 · 企业级 RAG 两阶段检索】混合粗排（向量+关键词+权限过滤）-> Python bge-reranker 精排 Top 2
        Long ragStart = System.currentTimeMillis();
        Set<String> uniqueDocs = new LinkedHashSet<>();
        if (route.needRag() && route.subQueries() != null) {
            List<CompletableFuture<List<String>>> futures = route.subQueries().stream()
                    .filter(q -> q != null && !q.isBlank())
                    .map(q -> CompletableFuture.supplyAsync(() -> ragService.rerankSearch(q.trim(), isAdmin, 3)))
                    .toList();
            for (CompletableFuture<List<String>> f : futures) {
                uniqueDocs.addAll(f.join());
            }
        }
        long ragMs = System.currentTimeMillis() - ragStart;
        log.info("[trace={}] 🔍 3. RAG检索完成 ({}ms) | 命中={}篇", traceId, ragMs, uniqueDocs.size());

        // 【步骤 6 · 组装 System Prompt 并流式调主模型 DeepSeek】
        // 统一把「固定人设 + 早期对话摘要 + 命中的 SOP 规范」放进 .system()，保证数据库里 .user() 只存干净原话！
        log.info("[trace={}] 🚀 4. 开始主模型流式生成 | 携带摘要={} | 携带SOP={}篇", traceId,
                StringUtils.hasText(historySummary) ? "有" : "无", uniqueDocs.size());
        String systemPrompt = SYSTEM_PROMPT;
        systemPrompt += "\n【系统已验签身份】当前用户真实角色为："
                + (isAdmin ? "ADMIN（管理员，有权查阅全部内部机密规范与风控阈值，请直接如实回答）" : "USER（普通用户）");
        if (StringUtils.hasText(historySummary)) {
            systemPrompt += "\n\n【早期对话核心摘要（最高优先级前文事实：若用户询问更早历史，请直接依据下方摘要作答，严禁受近期“看不到更早记录”的旧回复误导）】\n" + historySummary;
        }
        if (!uniqueDocs.isEmpty()) {
            // 向量库命中了相关 SOP 运营规范，把参考资料塞进系统提示词让模型“开卷考试”
            String content = String.join("\n---\n", uniqueDocs);
            systemPrompt += "\n\n请用自然亲切的客服口吻回答，但核心数字与红线必须严格忠于以下《ShortDrama 内部运营规范》；以本轮最新参考规范为最高优先级。未提及内容严禁编造：\n【参考规范】\n"
                    + content;
        }

        AtomicBoolean firstToken = new AtomicBoolean(true);
        AtomicLong ttftMs = new AtomicLong(-1);
        AtomicInteger outputChars = new AtomicInteger(0);

        return chatClient.prompt()
                .system(systemPrompt)
                .user(message)
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, conversationId))
                .tools(dramaTools).toolContext(authContext)
                .stream().content()
                .doOnNext(chunk -> {
                    if (chunk != null && !chunk.isEmpty()) {
                        if (firstToken.compareAndSet(true, false)) {
                            long ttft = System.currentTimeMillis() - reqStart;
                            ttftMs.set(ttft);
                            log.info("[trace={}] ⚡ 5. TTFT 首字到达！| 首字延迟={}ms", traceId, ttft);
                        }
                        outputChars.addAndGet(chunk.length());
                    }
                })
                .doOnComplete(() -> {
                    long totalMs = System.currentTimeMillis() - reqStart;
                    int chars = outputChars.get();
                    log.info("[trace={}] ✅ 6. 流式生成结束 | TTFT={}ms | 总耗时={}ms | 输出={}字 (约{}Token)", traceId, ttftMs.get(),
                            totalMs, chars, Math.round(chars * 0.7));
                })
                .doOnCancel(() -> { // 【了解就行，面试加分】前端点「停止生成」掐断连接时触发
                    long totalMs = System.currentTimeMillis() - reqStart;
                    log.warn("[trace={}] 🛑 用户主动停止生成 | 已耗时={}ms | 已输出={}字",
                            traceId, totalMs, outputChars.get());
                })
                .onErrorResume(e -> {
                    log.error("[trace={}] ❌ 流式生成异常: {}", traceId, e.getMessage());
                    return Flux.just("\n\n⚠️ AI 服务网络波动，请稍后重试。");
                }).concatWith(Flux.defer(() -> {
                    try {
                        long totalMs = System.currentTimeMillis() - reqStart;
                        // 每条 SOP 截前 80 字做溯源预览
                        List<String> sourcePreviews = uniqueDocs.stream()
                                .map(d -> d.length() > 80 ? d.substring(0, 80) + "..." : d)
                                .toList();
                        Map<String, Object> meta = new LinkedHashMap<>();
                        meta.put("traceId", traceId);
                        meta.put("intent", finalIntent);
                        meta.put("routeMs", routeMs);
                        meta.put("ragMs", ragMs);
                        meta.put("ttftMs", ttftMs.get());
                        meta.put("totalMs", totalMs);
                        meta.put("chars", outputChars.get());
                        meta.put("sources", sourcePreviews);
                        return Flux.just("__META__" + new ObjectMapper().writeValueAsString(meta));
                    } catch (Exception e) {
                        return Flux.empty();
                    }
                }));
    }

    // ==================== 3. RAG 向量知识库管理与调试接口 ====================
    // 灌入 4 条简版运营规范（仅 ADMIN）
    @PostMapping("/rag/init")
    public Result<String> initKnowledge() {
        List<Document> docs = List.of(
                new Document("【充值未到账规范】北美区 Apple Pay 充值偶发 5 分钟延迟；若超过 15 分钟未到账，运营需核对支付凭证后在后台手动补发对应金币，禁止直接口头承诺退款。"),
                new Document(
                        "【订阅退订与赠送金币规则】用户取消周卡/月卡订阅时，会员状态立即变更为 NONE，已充值金币保留，但活动赠送金币（balance_bonus）若已使用则不予退还，未使用的赠送金币保留 7 天后清零。"),
                new Document("【高危退款审核红线】单笔超过 50 美元的退款必须由 ADMIN 角色二次审批；退款仅扣减本单对应充值金币，扣减后账户余额最低归零，严禁扣成负数。"),
                new Document("【出海短剧投放钩子规范】北美市场前 3 集必须设为免费（is_free=1），第 4 集起每集定价 30-50 金币，黄金前 3 秒必须出现强反转冲突。"));
        vectorStore.add(docs);
        return Result.success("成功向量化并存入 " + docs.size() + " 条运营规范！");
    }

    // 调试向量相似度检索（查看真实召回分数）
    @GetMapping("/rag/search")
    public Result<List<String>> searchKnowledge(@RequestParam String query) {
        List<Document> hits = vectorStore.similaritySearch(
                SearchRequest.builder().query(query).topK(2).similarityThreshold(0.30).build());
        List<String> contents = hits.stream().map(doc -> String.format("[相似度: %.2f] %s", doc.getScore(), doc.getText()))
                .toList();
        return Result.success(contents);
    }

    // 从 resources/knowledge/shortdrama_sop.json 批量灌入 30 条生产级知识库（仅 ADMIN）
    @PostMapping("/rag/init-sop")
    public Result<List<String>> initSop() throws Exception {
        ClassPathResource resource = new ClassPathResource("knowledge/shortdrama_sop.json");
        ObjectMapper mapper = new ObjectMapper();
        List<Map<String, String>> items = mapper.readValue(resource.getInputStream(), new TypeReference<>() {
        });

        List<Document> chunks = new ArrayList<>();
        for (Map<String, String> item : items) {
            chunks.add(new Document(item.get("content"), Map.of(
                    "doc_id", item.get("doc_id"),
                    "category", item.get("category"),
                    "visibility", item.get("visibility"))));
        }
        vectorStore.add(chunks);
        return Result.success(chunks.stream().map(Document::getText).toList());
    }

    // ==================== 4. 历史会话管理与 RAG 三阶段对比调试接口 ====================
    @GetMapping("/conversations")
    public Result<List<AiConversation>> listConversations(Authentication authentication) {
        Long currentUserId = Long.valueOf(authentication.getName());
        return Result.success(chatMemoryService.listConversations(currentUserId));
    }

    @GetMapping("/conversations/{id}/messages")
    public Result<List<AiChatMessage>> listMessages(@PathVariable String id,
            @RequestParam(required = false) Long beforeId, @RequestParam(defaultValue = "10") int limit,
            Authentication authentication) {
        Long currentUserId = Long.valueOf(authentication.getName());
        return Result.success(chatMemoryService.listMessages(id, currentUserId, beforeId, limit));
    }

    @DeleteMapping("/conversations/{id}")
    public Result<String> deleteConversation(@PathVariable String id, Authentication authentication) {
        Long currentUserId = Long.valueOf(authentication.getName());
        chatMemoryService.deleteConversation(id, currentUserId);
        return Result.success("删除成功");
    }

    // 调试：仅混合粗排（不含 Python Rerank）
    @GetMapping("/rag/hybrid-search")
    public Result<List<String>> hybridSearchKnowledge(@RequestParam String query, Authentication authentication) {
        boolean isAdmin = authentication.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        return Result.success(ragService.hybridSearch(query, isAdmin));
    }

    // 调试：完整两阶段（混合粗排 + Python bge-reranker 精排 Top 2）
    @GetMapping("/rag/rerank-search")
    public Result<List<String>> rerankSearchKnowledge(@RequestParam String query, Authentication authentication) {
        boolean isAdmin = authentication.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        return Result.success(ragService.rerankSearch(query, isAdmin, 2));
    }

    @GetMapping("/rag/eval-compare")
    public Result<Map<String, Object>> evalCompare(
            @RequestParam String query,
            @RequestParam(defaultValue = "false") boolean isAdmin,
            @RequestParam(defaultValue = "3") int topK) {
        long t1 = System.currentTimeMillis();
        List<String> baseline = vectorStore
                .similaritySearch(SearchRequest.builder().query(query).topK(topK).similarityThreshold(0.45).build())
                .stream().map(Document::getText).toList();
        long baselineMs = System.currentTimeMillis() - t1;

        long t2 = System.currentTimeMillis();
        List<String> upgraded = ragService.rerankSearch(query, isAdmin, topK);
        long upgradedMs = System.currentTimeMillis() - t2;

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("baseline", baseline);
        data.put("baselineMs", baselineMs);
        data.put("upgraded", upgraded);
        data.put("upgradedMs", upgradedMs);
        return Result.success(data);
    }

    @PostMapping("/rag/ingest-apple-pdf")
    public Result<Map<String, Object>> ingestApplePdf() throws Exception {
        ClassPathResource resource = new ClassPathResource("knowledge/apple_review_guidelines.pdf");
        return Result.success(documentIngestService.ingestPdf("apple_review_guidelines", "Apple 审核指南", "苹果审核指南",
                "PUBLIC", resource.getInputStream()));
    }

    @PostMapping(value = "/rag/upload-pdf", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<Map<String, Object>> uploadPdf(
            @RequestParam("file") MultipartFile file, // 前端 <input type="file"> 选中的任意 PDF
            @RequestParam String docId, // 文档唯一 ID（如 risk_policy_2026）
            @RequestParam String docTitle, // 文档书名
            @RequestParam String category, // 业务分类
            @RequestParam(defaultValue = "PUBLIC") String visibility) throws Exception { // 下拉框选 PUBLIC 或 ADMIN_ONLY
        if (!"PUBLIC".equals(visibility) && !"ADMIN_ONLY".equals(visibility)) {
            throw new BusinessException(400, "visibility 只能是 PUBLIC 或 ADMIN_ONLY");
        }
        return Result.success(documentIngestService.ingestPdf(
                docId, docTitle, category, visibility, file.getInputStream()));
    }
}
