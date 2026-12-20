"""Video Generator — FastAPI Backend."""

import os
from contextlib import asynccontextmanager
from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware
from fastapi.staticfiles import StaticFiles  # noqa: F401

from .database import init_db, load_runtime_settings
from .routers import generate, tasks, config, ai
from .security import auth_middleware

DEFAULT_CORS_ORIGINS = "https://ty66666.cloud,https://www.ty66666.cloud,http://localhost:5180"


def _cors_origins() -> list[str]:
    """CORS 白名单：`VIDEO_CORS_ORIGINS` 环境变量（逗号分隔），默认仅线上域名与本地开发端口。"""
    raw = os.environ.get("VIDEO_CORS_ORIGINS", DEFAULT_CORS_ORIGINS)
    return [o.strip().rstrip("/") for o in raw.split(",") if o.strip()]


@asynccontextmanager
async def lifespan(app: FastAPI):
    """Initialize database on startup."""
    init_db()
    load_runtime_settings()
    yield


app = FastAPI(
    title="文生视频平台",
    description="Text-to-Video Generation Platform",
    version="1.0.0",
    lifespan=lifespan,
)

# 鉴权：除 /api/health 外，所有 /api/** 必须携带访问令牌（VIDEO_API_TOKEN）
app.middleware("http")(auth_middleware)

# CORS：仅允许显式白名单来源（不再使用 *），且不启用 credentials
# 注意：CORS 在鉴权之后注册 -> 包在鉴权外层，401 响应也能带 CORS 头
app.add_middleware(
    CORSMiddleware,
    allow_origins=_cors_origins(),
    allow_credentials=False,
    allow_methods=["GET", "POST", "PUT", "DELETE", "OPTIONS"],
    allow_headers=["Authorization", "X-API-Token", "Content-Type"],
)

# Routers
app.include_router(generate.router, prefix="/api", tags=["生成"])
app.include_router(tasks.router, prefix="/api", tags=["任务"])
app.include_router(config.router, prefix="/api", tags=["配置"])
app.include_router(ai.router, prefix="/api/ai", tags=["AI辅助"])


@app.get("/api/health")
async def health():
    return {"status": "ok", "version": "1.0.0"}
