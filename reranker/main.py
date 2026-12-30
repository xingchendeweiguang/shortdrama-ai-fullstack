import os
import time

# 1. 必须在导入模型库之前设置：走国内 HuggingFace 镜像秒下模型，绝不超时
os.environ["HF_ENDPOINT"] = "https://hf-mirror.com"

from fastapi import FastAPI
from pydantic import BaseModel
from fastembed.rerank.cross_encoder import TextCrossEncoder

# 2. 创建 FastAPI 应用（等价于 Spring Boot Web，自带 Swagger: http://localhost:8001/docs）
app = FastAPI(title="ShortDrama Reranker Sidecar")

# 3. 启动时加载智源中英双语精排模型 bge-reranker-base（缓存强制放 D 盘，绝不碰 C 盘）
print("正在加载 bge-reranker-base 精排模型（首次会自动下载到 D 盘）...")
reranker = TextCrossEncoder(
    model_name="BAAI/bge-reranker-base",
    cache_dir=os.getenv(
        "RERANKER_CACHE_DIR",
        os.path.join(os.path.dirname(os.path.abspath(__file__)), "model-cache"),
    ),
)
print("bge-reranker-base 加载完成，准备接单！")


# 4. 入参 JSON 结构（等价于 Java Request DTO / TS interface）
class RerankRequest(BaseModel):
    query: str            # 用户提问
    documents: list[str]  # Java 混合检索粗捞出的候选文档列表
    top_n: int = 5        # 精排后返回最准的前几条，默认 Top 2
    min_score: float = 0.0 # 精排及格线：bge-reranker-base 是 Logit 分，相关通常 >0，完全无关通常是负数

@app.get("/health")
def health():
    return {"status": "ok", "model": "BAAI/bge-reranker-base"}


# 5. 暴露 POST /rerank 给 Java 后端调用（等价于 @PostMapping("/rerank")）
@app.post("/rerank")
def rerank(req: RerankRequest):
    if not req.documents:
        return {"results": [], "cost_ms": 0}

    start = time.time()
    # 交叉编码器核心：把 (query, 每篇doc) 逐对拼在一起精读打分
    scores = list(reranker.rerank(req.query, req.documents))
    cost_ms = round((time.time() - start) * 1000)

    # 按精排分数从高到低排序，截出前 top_n 条返回给 Java
    ranked = sorted(
        [
            {"index": i, "score": round(float(s), 5), "document": doc}
            for i, (doc, s) in enumerate(zip(req.documents, scores))
            if(float(s)>=req.min_score)
        ],
        key=lambda x: x["score"],
        reverse=True,
    )[: req.top_n]

    top1_score = ranked[0]["score"] if ranked else "全部不及格"
    print(f"[Rerank] query='{req.query}' | 候选={len(req.documents)}篇 | 耗时={cost_ms}ms | Top1得分={top1_score}")
    for rank, item in enumerate(ranked, start=1):
        preview = item["document"].replace("\n", " ")[:40]
        print(f"   Top{rank} (原粗排#{item['index'] + 1}) | score={item['score']:>8.4f} | {preview}...")
    return {"results": ranked, "cost_ms": cost_ms}
