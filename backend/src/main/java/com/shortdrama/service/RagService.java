package com.shortdrama.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * 企业级 RAG 两阶段检索服务
 * 1. 第一阶段（粗排 hybridSearch）：向量语义搜索 + PostgreSQL 字面关键词搜索 + JWT 角色硬过滤（安全木桶双路拦截）
 * 2. 第二阶段（精排 rerankSearch）：跨进程调用 Python FastAPI bge-reranker-base
 * 侧车打分重排，带严格超时与降级兜底
 */
@Service
public class RagService {
    private final VectorStore vectorStore; // 左腿：pgvector 语义搜索
    private final JdbcTemplate ragJdbcTemplate; // 右腿：PostgreSQL 原生 SQL 字面精准搜索
    private final RestClient rerankClient; // 精排客户端：调用本地 Python 8001 侧车

    public RagService(VectorStore vectorStore, @Qualifier("ragJdbcTemplate") JdbcTemplate ragJdbcTemplate) {
        // 跨服务调用必须设严格超时，防侧车卡死拖垮 Java 线程池
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(1500);
        factory.setReadTimeout(15000);
        factory.setProxy(java.net.Proxy.NO_PROXY); // 强制本机直连，防系统代理/梯子劫持 localhost:8001
        this.rerankClient = RestClient.builder().baseUrl("http://127.0.0.1:8001").requestFactory(factory).build();
        this.vectorStore = vectorStore;
        this.ragJdbcTemplate = ragJdbcTemplate;
    }

    /**
     * 第一阶段 · 混合检索粗排（左腿语义 + 右腿 Ctrl+F 字面匹配，LinkedHashSet 去重保序）
     */
    public List<String> hybridSearch(String query, boolean isAdmin) {
        Set<String> uniqueDocs = new LinkedHashSet<>();

        // 【左腿 · 向量语义搜索】听懂大白话同义词，非管理员在 SQL 层硬过滤仅查 PUBLIC
        SearchRequest.Builder reqBuilder = SearchRequest.builder().query(query).topK(6).similarityThreshold(0.45);
        if (!isAdmin) {
            reqBuilder.filterExpression("visibility == 'PUBLIC'");
        }
        List<Document> vectorHits = vectorStore.similaritySearch(reqBuilder.build());
        for (Document doc : vectorHits) {
            uniqueDocs.add(doc.getText());
        }

        uniqueDocs.addAll(keywordExactSearch(query, isAdmin));

        return new ArrayList<>(uniqueDocs);
    }

    private List<String> keywordExactSearch(String query, boolean isAdmin) {
        Set<String> hits = new LinkedHashSet<>();
        // 【右腿 · 字面精准搜索】专治错误码/数字/英文术语漏召回，同样按 isAdmin 锁死权限防泄密
        String sql = isAdmin ? "SELECT content FROM vector_store WHERE content ILIKE ? LIMIT 5"
                : "SELECT content FROM vector_store WHERE content ILIKE ? AND metadata->>'visibility' = 'PUBLIC' LIMIT 5";

        // 抠出连续 3 位以上字母/数字/下划线词（过滤 1~2 位短词防噪音爆炸），? 占位符防 SQL 注入
        Matcher matcher = Pattern.compile("[A-Za-z0-9_.]{3,}").matcher(query);
        while (matcher.find()) {
            String kw = matcher.group();
            List<String> kwHits = ragJdbcTemplate.queryForList(sql, String.class, "%" + kw + "%");
            hits.addAll(kwHits);
        }
        // 新增：通用中文短词兜底（专治用户直接发「网络钓鱼」「画中画」「冷静期」等 2~8 字关键词）
        String[] segments = query.trim().split("[\\s，。！？、；：,.:;?!()（）]+");
        for (String seg : segments) {
            if (seg.matches("[\\u4e00-\\u9fa5]{2,8}")) {
                List<String> zhHits = ragJdbcTemplate.queryForList(sql, String.class, "%" + seg + "%");
                hits.addAll(zhHits);
            }
        }
        return new ArrayList<>(hits);
    }

    /**
     * 第二阶段 · 混合粗排 + Python bge-reranker-base 交叉编码器精排（失败自动降级回退粗排原序）
     */
    public List<String> rerankSearch(String query, boolean isAdmin, int topN) {
        List<String> candidates = hybridSearch(query, isAdmin);
        // 短路优化：只有 0 篇候选无需排序，省 1 次跨进程 HTTP 开销
        if (candidates.isEmpty()) {
            return candidates;
        }

        try {
            Map<String, Object> body = Map.of("query", query, "documents", candidates, "top_n", topN);
            Map<?, ?> resp = rerankClient.post().uri("/rerank").body(body).retrieve().body(Map.class);
            if (resp != null && resp.get("results") instanceof List<?> results) {
                List<String> reranked = new ArrayList<>();
                for (Object item : results) {
                    if (item instanceof Map<?, ?> map && map.get("document") instanceof String doc) {
                        reranked.add(doc);
                    }
                }

                if (reranked.isEmpty()) {
                    List<String> exactHits = keywordExactSearch(query, isAdmin);
                    if (!exactHits.isEmpty()) {
                        List<String> fallback = expandToParentChunks(
                                exactHits.subList(0, Math.min(2, exactHits.size())), isAdmin);
                        return fallback.stream()
                                .map(d -> "【字面精确命中线索（未过精排高分线，仅向用户客观提及原文线索，并反问确认真实意图）】\n" + d)
                                .toList();
                    }
                }

                return expandToParentChunks(reranked, isAdmin);

            }
        } catch (

        Exception e) {
            // 非核心增强链路优雅降级：侧车挂了/超时绝不炸穿主对话
            System.err.println("Python Reranker 侧车调用失败，自动降级回退原序: " + e.getMessage());
        }
        return candidates.subList(0, Math.min(topN, candidates.size()));
    }

    /**
     * 第三阶段 · 小块检索，大块召回（Parent-Child Chunking）
     * 精排命中任意子块后，若其带有 parent_id，则按 chunk_index 顺序捞出同章节完整父块并去重合并，防长条款截断
     */
    private List<String> expandToParentChunks(List<String> rerankedDocs, boolean isAdmin) {
        Set<String> finalDocs = new LinkedHashSet<>();
        Set<String> expandedParents = new LinkedHashSet<>(); // 去重：同一章节命中多个小块时只展开 1 次

        String findParentSql = isAdmin
                ? "SELECT metadata->>'parent_id' FROM vector_store WHERE content = ? LIMIT 1"
                : "SELECT metadata->>'parent_id' FROM vector_store WHERE content = ? AND metadata->>'visibility' = 'PUBLIC' LIMIT 1";

        String loadSiblingsSql = isAdmin
                ? "SELECT content FROM vector_store WHERE metadata->>'parent_id' = ? ORDER BY (metadata->>'chunk_index')::int ASC LIMIT 8"
                : "SELECT content FROM vector_store WHERE metadata->>'parent_id' = ? AND metadata->>'visibility' = 'PUBLIC' ORDER BY (metadata->>'chunk_index')::int ASC LIMIT 8";

        for (String doc : rerankedDocs) {
            List<String> parentIds = ragJdbcTemplate.queryForList(findParentSql, String.class, doc);
            String parentId = (parentIds.isEmpty() || parentIds.get(0) == null || parentIds.get(0).isBlank())
                    ? null
                    : parentIds.get(0);

            if (parentId == null) {
                finalDocs.add(doc); // 原有 30 篇独立 SOP 无 parent_id，100% 兼容原样放行
                continue;
            }
            if (!expandedParents.add(parentId)) {
                continue; // 该章节已经完整展开过，跳过避免重复塞给大模型烧 Token
            }

            List<String> siblings = ragJdbcTemplate.queryForList(loadSiblingsSql, String.class, parentId);
            if (siblings.isEmpty()) {
                finalDocs.add(doc);
            } else {
                // 把同章节所有小块按原序合体（第 2 块起去掉重复的【标题】第一行，拼成一整篇干净完整章节！）
                StringBuilder merged = new StringBuilder(siblings.get(0));
                for (int i = 1; i < siblings.size(); i++) {
                    String s = siblings.get(i);
                    int firstNewline = s.indexOf('\n');
                    merged.append("\n").append(firstNewline > 0 ? s.substring(firstNewline + 1) : s);
                }
                finalDocs.add(merged.toString());
            }
        }
        return new ArrayList<>(finalDocs);
    }
}
