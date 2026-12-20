"""安全模块：访问令牌鉴权、base_url 白名单、API Key 加密存储。

设计要点：
- 所有 `/api/**`（除 `/api/health`）都需要访问令牌（`VIDEO_API_TOKEN` 环境变量）。
  未配置令牌时**拒绝访问**（fail closed），避免误部署成裸奔服务。
- 令牌通过 `Authorization: Bearer <token>`、`X-API-Token` 头传递；
  `/api/videos/**` 额外允许 `?token=`（供 `<video src>` 无法带头部的场景使用）。
- API Key 在 SQLite 中加密存储（Fernet，密钥来自 `VIDEO_ENCRYPTION_KEY` 或自动生成的
  `data/.secret_key`）；也支持用环境变量（`RUNWAY_API_KEY` / `KLING_API_KEY` /
  `SEEDANCE_API_KEY`）直接提供，环境变量优先于数据库。
- 厂商 base_url 只允许官方域名（可用 `VIDEO_ALLOWED_BASE_HOSTS` 追加），防止被改成
  任意地址导致 Key/流量被转发到第三方。
"""

import hmac
import logging
import os
from urllib.parse import urlparse

from fastapi import Request
from fastapi.responses import JSONResponse

from .database import DATA_DIR

logger = logging.getLogger(__name__)

# ---------------------------------------------------------------------------
# 访问令牌
# ---------------------------------------------------------------------------

PUBLIC_PATHS = {"/api/health"}
TOKEN_ENV = "VIDEO_API_TOKEN"


def get_api_token() -> str:
    """当前配置的访问令牌；为空表示服务端未启用（将拒绝所有受保护请求）。"""
    return os.environ.get(TOKEN_ENV, "").strip()


def _extract_token(request: Request) -> str:
    auth = request.headers.get("authorization", "")
    if auth.lower().startswith("bearer "):
        token = auth[7:].strip()
        if token:
            return token
    token = request.headers.get("x-api-token", "").strip()
    if token:
        return token
    # 仅视频流端点允许 query 参数（<video src> 无法设置请求头）
    if request.url.path.startswith("/api/videos/"):
        return request.query_params.get("token", "").strip()
    return ""


def _unauthorized(detail: str, status_code: int) -> JSONResponse:
    return JSONResponse(status_code=status_code, content={"detail": detail})


async def auth_middleware(request: Request, call_next):
    """FastAPI HTTP 中间件：保护所有 /api/** 接口。"""
    path = request.url.path
    if not path.startswith("/api/") or path in PUBLIC_PATHS or request.method == "OPTIONS":
        return await call_next(request)

    expected = get_api_token()
    if not expected:
        return _unauthorized(
            "服务端未配置访问令牌（环境变量 VIDEO_API_TOKEN），已拒绝访问", 503
        )

    given = _extract_token(request)
    if not given or not hmac.compare_digest(given, expected):
        return _unauthorized("未授权：缺少或无效的访问令牌", 401)

    return await call_next(request)


# ---------------------------------------------------------------------------
# 厂商 API Key：环境变量优先 + 数据库加密存储
# ---------------------------------------------------------------------------

PROVIDER_KEY_ENVS = {
    "runway": "RUNWAY_API_KEY",
    "kling": "KLING_API_KEY",
    "seedance": "SEEDANCE_API_KEY",
}

ENC_PREFIX = "enc:v1:"
_ENC_KEY_FILE = DATA_DIR / ".secret_key"


def _get_fernet():
    """获取 Fernet 实例。密钥来源：VIDEO_ENCRYPTION_KEY 环境变量 > data/.secret_key。"""
    from cryptography.fernet import Fernet

    env_key = os.environ.get("VIDEO_ENCRYPTION_KEY", "").strip()
    if env_key:
        return Fernet(env_key.encode())
    if _ENC_KEY_FILE.exists():
        key = _ENC_KEY_FILE.read_text().strip()
        if key:
            return Fernet(key.encode())
    key = Fernet.generate_key()
    _ENC_KEY_FILE.write_bytes(key)
    try:
        os.chmod(_ENC_KEY_FILE, 0o600)
    except OSError:
        pass
    logger.info("已生成 API Key 加密密钥文件: %s", _ENC_KEY_FILE)
    return Fernet(key)


def encrypt_secret(value: str) -> str:
    """加密 API Key；已加密值原样返回，空值原样返回。"""
    if not value or value.startswith(ENC_PREFIX):
        return value
    token = _get_fernet().encrypt(value.encode()).decode()
    return ENC_PREFIX + token


def decrypt_secret(value: str) -> str:
    """解密 API Key；非加密的旧明文原样返回（兼容历史数据）。"""
    if not value or not value.startswith(ENC_PREFIX):
        return value
    from cryptography.fernet import InvalidToken

    try:
        return _get_fernet().decrypt(value[len(ENC_PREFIX):].encode()).decode()
    except InvalidToken:
        logger.warning("API Key 解密失败（加密密钥可能已更换）")
        return ""


def resolve_api_key(provider: str, config) -> str:
    """解析厂商真实 API Key：环境变量优先，其次数据库（解密）。"""
    env_name = PROVIDER_KEY_ENVS.get(provider, "")
    if env_name:
        env_val = os.environ.get(env_name, "").strip()
        if env_val:
            return env_val
    if config is None:
        return ""
    return decrypt_secret(config.api_key or "")


def migrate_encrypt_keys(db) -> int:
    """把数据库中历史明文 API Key 加密（启动时调用）。返回迁移条数。"""
    from .models import ApiConfig

    migrated = 0
    for cfg in db.query(ApiConfig).all():
        if cfg.api_key and not cfg.api_key.startswith(ENC_PREFIX):
            cfg.api_key = encrypt_secret(cfg.api_key)
            migrated += 1
    if migrated:
        db.commit()
        logger.info("已加密 %d 条历史明文 API Key", migrated)
    return migrated


# ---------------------------------------------------------------------------
# base_url 白名单
# ---------------------------------------------------------------------------

# 各厂商官方 API 域名（不含端口/路径）
ALLOWED_BASE_HOSTS = {
    "runway": {"api.dev.runwayml.com", "api.runwayml.com"},
    "kling": {"api.klingai.com", "api-beijing.klingai.com"},
    "seedance": {"ark.cn-beijing.volces.com"},
    "mock": set(),
}

_LOOPBACK_HOSTS = {"localhost", "127.0.0.1", "::1"}


def _extra_allowed_hosts() -> set:
    raw = os.environ.get("VIDEO_ALLOWED_BASE_HOSTS", "")
    return {h.strip().lower() for h in raw.split(",") if h.strip()}


def validate_base_url(provider: str, base_url: str) -> tuple[bool, str]:
    """校验厂商 base_url 是否在允许的官方域名内。空值表示使用默认地址，合法。"""
    if not base_url:
        return True, ""
    if provider == "mock":
        return False, "mock 模式不需要 base_url"

    parsed = urlparse(base_url.strip())
    if parsed.scheme not in ("https", "http"):
        return False, "base_url 必须以 https:// 开头"
    if parsed.username or parsed.password:
        return False, "base_url 不能包含用户名/密码"
    host = (parsed.hostname or "").lower()
    allowed = ALLOWED_BASE_HOSTS.get(provider, set()) | _extra_allowed_hosts()
    if host not in allowed:
        return (
            False,
            f"base_url 域名 {host or '(空)'} 不在 {provider} 允许的官方域名内；"
            f"如需使用代理域名请设置环境变量 VIDEO_ALLOWED_BASE_HOSTS",
        )
    if parsed.scheme == "http" and host not in _LOOPBACK_HOSTS:
        return False, "base_url 必须使用 https（仅本机回环地址允许 http）"
    return True, ""


def resolve_base_url(provider: str, base_url: str) -> str:
    """返回可安全使用的 base_url：校验通过原样返回，否则回退空串（用适配器默认地址）。"""
    ok, msg = validate_base_url(provider, base_url or "")
    if ok:
        return (base_url or "").strip().rstrip("/")
    logger.warning("忽略不在白名单内的 base_url: provider=%s url=%s (%s)", provider, base_url, msg)
    return ""
