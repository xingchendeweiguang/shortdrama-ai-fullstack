package com.shortdrama.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.text.Normalizer;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.shortdrama.exception.BusinessException;

@Service
public class DocumentIngestService {
    private final VectorStore vectorStore;
    private final JdbcTemplate ragJdbcTemplate;

    public DocumentIngestService(VectorStore vectorStore, @Qualifier("ragJdbcTemplate") JdbcTemplate ragJdbcTemplate) {
        this.vectorStore = vectorStore;
        this.ragJdbcTemplate = ragJdbcTemplate;
    }

    // 【核心必掌握思路，具体 码位了解就行不用背】rawText=

    // 消灭 PDF 字体导出的康熙部首（NFKC）+ CJK 简化部首假汉字
    private String normalizeCjkRadicals(String text) {
        // 第 1 关：JDK 原生 NFKC 归一化，一键还原 95% 康熙部首（如 ⽤→用、⼾→户、⽹→网）及全角字符
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFKC);

        // 第 2 关：兜底替换 NFKC 故意保留的 18 个 CJK 简化部首（用 码位防肉眼看花）
        String fakeRadicals = "\u2ED3\u2EDA\u2ED4\u2EC5\u2ECB\u2EDB\u2EE8\u2EE3\u2EE5\u2E9F\u2EE9\u2EA0\u2EC6\u2EC9\u2ED8\u2EDC\u2EDD\u2EE2";
        String realHanzi = "长页门见车风麦骨鱼母黄民角贝青飞食马";

        StringBuilder sb = new StringBuilder(normalized.length());
        for (int i = 0; i < normalized.length(); i++) {
            char c = normalized.charAt(i);
            int idx = fakeRadicals.indexOf(c); // 看看当前字在不在这 18 个假部首里
            sb.append(idx >= 0 ? realHanzi.charAt(idx) : c); // 在就换成对应位置的真汉字，不在原样保留
        }
        return sb.toString();
    }

    public String extractAndCleanPdf(InputStream pdfStream) throws IOException {
        byte[] pfdBytes = pdfStream.readAllBytes();
        String rawText;
        int pages;
        try (PDDocument document = Loader.loadPDF(pfdBytes)) {
            pages = document.getNumberOfPages();
            rawText = new PDFTextStripper().getText(document);
        }
        int validChars = rawText.replaceAll("\\s+", "").length();
        if (pages == 0 || validChars / pages < 20) {
            throw new BusinessException(400, "疑似扫描件或图片型 PDF，未提取到有效文字层，请先进行 OCR 处理");
        }
        // 【清洗 + 粘合假折行】过滤网页打印噪音，把被纸张宽度强行劈断的中文行重新粘合
        rawText = normalizeCjkRadicals(rawText);
        String[] lines = rawText.replace("\r\n", "\n").replace("\r", "\n").split("\n");
        StringBuilder sb = new StringBuilder();
        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.isEmpty() || "View in English".equals(line) || line.contains("developer.apple.com")
                    || line.matches("\\d+/\\d+") || line.matches("^\\d{4}/\\d{1,2}/\\d{1,2}.*")) {
                continue;
            }
            boolean isHeadingOrItem = line.matches("^\\d+(\\.\\d+)+\\s+.*") || line.matches("^\\([a-z0-9]+\\).*");
            if (isHeadingOrItem) {
                sb.append("\n\n").append(line).append("\n"); // 章节标题或 (a) 子条款独立成段
            } else {
                sb.append(line);
                if (line.matches(".*[。！？：]$")) {
                    sb.append("\n"); // 遇到句尾标点才换行，否则无缝粘回上一行
                }
            }
        }
        return sb.toString().replaceAll("\n{3,}", "\n\n").trim();
    }

    // 小卡片内部结构：同时记住「亲爹章节编号」和「卡片正文」
    private record ChunkItem(String parentId, String content) {
    }

    public List<ChunkItem> splitWithHeadingAndOverlap(String cleanText, String docId, String docTitle,
            int chunkSize, int overlap) {
        List<ChunkItem> chunks = new ArrayList<>();
        String[] paragraphs = cleanText.split("\n+");
        String currentHeading = "总览";
        StringBuilder current = new StringBuilder();

        for (String para : paragraphs) {
            String p = para.trim();
            if (p.isEmpty())
                continue;

            // 1. 遇到新章节标题：结算上一章，切换新标题
            if (p.matches("^\\d+(\\.\\d+)+\\s+.*") && p.length() <= 60) {
                if (!current.isEmpty()) {
                    chunks.add(new ChunkItem(docId + "#" + currentHeading,
                            "【" + docTitle + " · " + currentHeading + "】\n" + current.toString().trim()));
                    current.setLength(0);
                }
                currentHeading = p;
                continue;
            }

            // 2. 【递归降级切分】如果单段本身超 chunkSize(400)，按中文/英文句号拆成句子，彻底消灭 1325 字超长块！
            List<String> units = (p.length() > chunkSize) ? splitLongParagraph(p, chunkSize) : List.of(p);
            for (String unit : units) {
                if (!current.isEmpty() && current.length() + unit.length() > chunkSize) {
                    String finished = current.toString().trim();
                    chunks.add(new ChunkItem(docId + "#" + currentHeading,
                            "【" + docTitle + " · " + currentHeading + "】\n" + finished));
                    // 3. 【整句边界 Overlap】往后找最近的句号/逗号/空格再起头，绝不劈断 Apple/App 英文单词！
                    String tail = extractCleanOverlap(finished, overlap);
                    current.setLength(0);
                    if (!tail.isEmpty()) {
                        current.append(tail).append("\n");
                    }
                }
                current.append(unit).append("\n");
            }
        }
        if (!current.isEmpty()) {
            chunks.add(new ChunkItem(docId + "#" + currentHeading,
                    "【" + docTitle + " · " + currentHeading + "】\n" + current.toString().trim()));
        }
        return chunks;
    }

    // 把超长单段先按句号/分号切，单句仍超限才硬切
    private List<String> splitLongParagraph(String para, int maxLen) {
        List<String> result = new ArrayList<>();
        String[] sentences = para.split("(?<=[。！？；;])");
        for (String s : sentences) {
            String trimmed = s.trim();
            if (trimmed.isEmpty())
                continue;
            for (int i = 0; i < trimmed.length(); i += maxLen) {
                result.add(trimmed.substring(i, Math.min(i + maxLen, trimmed.length())));
            }
        }
        return result;
    }

    // 截 Overlap 时自动避开劈断半个英文词，从最近的标点或空格后开始留重叠
    private String extractCleanOverlap(String text, int overlap) {
        if (text.length() <= overlap)
            return text;
        String raw = text.substring(text.length() - overlap);
        int cut = Math.max(raw.indexOf('。'), Math.max(raw.indexOf('，'), raw.indexOf(' ')));
        return (cut > 0 && cut < raw.length() - 15) ? raw.substring(cut + 1).trim() : raw.trim();
    }

    public Map<String, Object> ingestPdf(String docId, String docTitle, String category, String visibility,
            InputStream pdfStream) throws Exception {
        long start = System.currentTimeMillis();
        // 1. 解析 + 清洗
        String cleanText = extractAndCleanPdf(pdfStream);
        // 2. 算整份文档内容 SHA-256 指纹（实战错题本 #15：防重复上传！）
        String contentHash = sha256(cleanText);

        Integer sameCount = ragJdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM vector_store WHERE metadata->>'doc_id' = ? AND metadata->>'content_hash' = ?",
                Integer.class, docId, contentHash);
        if (sameCount != null && sameCount > 0) {
            return Map.of("status", "SKIPPED", "msg", "文档内容哈希未变化，跳过重复入库（已存在 " + sameCount + " 块）",
                    "docId", docId, "contentHash", contentHash);
        }

        // 3. 若该 doc_id 有旧版本块：只精准删这一份文档的旧块，绝不清全表（不动原有 30 篇 SOP！）
        int deletedOld = ragJdbcTemplate.update("DELETE FROM vector_store WHERE metadata->>'doc_id' = ?", docId);

        // 4. 智能切分（400字/块 + 80字重叠 + 注入父标题）
        List<ChunkItem> textChunks = splitWithHeadingAndOverlap(cleanText, docId, docTitle, 400, 80);
        List<Document> docs = new ArrayList<>();
        for (int i = 0; i < textChunks.size(); i++) {
            ChunkItem item = textChunks.get(i);
            docs.add(new Document(item.content(), Map.of(
                    "doc_id", docId,
                    "parent_id", item.parentId(), // ← 新增：每张小卡盖上亲爹章节编号！
                    "content_hash", contentHash,
                    "category", category,
                    "visibility", visibility,
                    "chunk_index", i)));
        }

        // 5. 批量转 512 维向量写入 pgvector
        vectorStore.add(docs);
        long costMs = System.currentTimeMillis() - start;

        return Map.of(
                "status", "SUCCESS",
                "docId", docId,
                "cleanChars", cleanText.length(),
                "deletedOldChunks", deletedOld,
                "insertedChunks", docs.size(),
                "costMs", costMs,
                "sampleChunk", docs.isEmpty() ? "" : docs.get(0).getText());
    }

    private String sha256(String text) throws Exception {
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder();
        for (byte b : hash) {
            hex.append(String.format("%02x", b));
        }
        return hex.toString();
    }
}
