# ShortDrama AI Fullstack — 出海短剧业务与智能客服全栈平台

> 一个面向真实出海短剧运营与客服场景的 **AI 全栈项目**：React / TypeScript 前端工作台 + Java / Spring Boot 3 业务与安全底座 + MySQL / Redis / PostgreSQL (`pgvector`) + Python FastAPI 精排侧车 + RAG / Function Calling / MCP 集成与自动化评测闭环。

## 项目结构

```text
shortdrama-ai-fullstack/
├── backend/            # Spring Boot 3 + Spring Security (JWT) + Spring AI + MyBatis-Plus + MCP Server
├── frontend/           # React + TypeScript + Vite 管理后台与流式 AI 对话/溯源工作台
├── reranker/           # Python FastAPI 8001 轻量化推理侧车（bge-reranker-base 交叉编码器）
├── eval/               # 自动化 A/B 量化评测脚本与评测集
├── docker-compose.yml  # 一键拉起 MySQL 8 + Redis 7 + PostgreSQL pgvector
└── .env.example        # 环境变量配置模板
```

## 核心能力（持续完善中）

- **全栈业务与并发安全底座**：短剧/分集/订单/用户与退款工单审批（HITL），Spring Security + JWT 无状态鉴权、Redis Lua 原子限流（HTTP 429）、MySQL 条件更新防高并发重复退款。
- **离线文档 ETL 与混合检索 RAG**：Apache PDFBox 离线解析 + 扫描件探测 + Unicode 康熙/CJK 部首归一化清洗 + 递归切分 + `SHA-256` 防重局部更新 + Parent-Child 父子文档检索 + `pgvector` 与字面匹配混合粗排 + Python `bge-reranker` 交叉精排 + 双路 SQL 权限过滤。
- **全栈流式交互与可观测性**：前端 `fetch + ReadableStream` 拆包与 `AbortController` 停止生成、后端 `SLF4J` 链路追踪 ID 与分段计时、气泡下实时展示耗时与引用溯源。
- **对外能力暴露（MCP）**：基于 Spring AI `STATELESS` MCP Server 暴露隔离的只读业务工具，使用独立 `X-MCP-API-Key` 限制凭证权限边界。

## 快速启动（本地开发）

1. 复制 `.env.example` 为 `.env` 并填入 `DEEPSEEK_API_KEY` 与模型路径。
2. 启动基础中间件（MySQL / Redis / pgvector）：
   ```bash
   docker compose up -d mysql redis pgvector
   ```
3. 启动 Python 精排侧车（8001）：
   ```bash
   cd reranker
   pip install -r requirements.txt
   uvicorn main:app --host 127.0.0.1 --port 8001
   ```
4. 启动 Java 后端（8080）：
   ```bash
   cd backend
   mvn spring-boot:run
   ```
5. 启动 React 前端（5173）：
   ```bash
   cd frontend
   npm install
   npm run dev
   ```

## 已知局限与后续迭代计划

- 离线 PDF 解析目前仅处理文字层 PDF，扫描型图片 PDF 仅做密度拦截提示，暂未集成 OCR / 复杂表格识别；
- 混合检索关键词分支采用 PostgreSQL `ILIKE` 匹配，大规模文档场景下应演进为中文分词 BM25（如 Elasticsearch）；
- 正在持续补齐核心 JUnit/事务集成测试、前端知识库管理闭环页与对齐后的盲测评测报告。
