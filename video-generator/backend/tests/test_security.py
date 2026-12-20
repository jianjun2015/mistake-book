"""安全加固测试：访问令牌鉴权、base_url 白名单、API Key 加密存储、CORS 白名单。"""
import pytest
from fastapi.testclient import TestClient

import backend.security as security
from backend.main import app
from backend.tests.conftest import TEST_API_TOKEN
from backend.database import SessionLocal
from backend.models import ApiConfig


def _make_client(token: str | None = TEST_API_TOKEN) -> TestClient:
    headers = {"Authorization": f"Bearer {token}"} if token is not None else {}
    return TestClient(app, headers=headers)


# ---------- 鉴权 ----------

def test_health_is_public():
    with TestClient(app) as c:
        assert c.get("/api/health").status_code == 200


def test_api_requires_token():
    with TestClient(app) as c:
        r = c.get("/api/config")
        assert r.status_code == 401
        assert "令牌" in r.json()["detail"]
        r = c.post("/api/generate", json={"prompt": "a cat", "provider": "mock"})
        assert r.status_code == 401
        r = c.delete("/api/tasks/whatever")
        assert r.status_code == 401


def test_wrong_token_rejected():
    with _make_client("wrong-token") as c:
        assert c.get("/api/config").status_code == 401


def test_x_api_token_header_accepted():
    with TestClient(app) as c:
        r = c.get("/api/config", headers={"X-API-Token": TEST_API_TOKEN})
        assert r.status_code == 200


def test_token_via_query_only_for_videos():
    with TestClient(app) as c:
        # /api/videos/ 允许 ?token=（<video src> 无法带请求头）
        r = c.get(f"/api/videos/nonexistent?token={TEST_API_TOKEN}")
        assert r.status_code == 404  # 认证已通过，只是任务不存在
        # 其他接口不允许 query 传令牌
        r = c.get(f"/api/config?token={TEST_API_TOKEN}")
        assert r.status_code == 401


def test_fail_closed_when_token_not_configured(monkeypatch):
    monkeypatch.setenv("VIDEO_API_TOKEN", "")
    with TestClient(app) as c:
        r = c.get("/api/config", headers={"Authorization": "Bearer anything"})
        assert r.status_code == 503
        assert "VIDEO_API_TOKEN" in r.json()["detail"]


def test_unauthorized_response_has_cors_header_for_allowed_origin(monkeypatch):
    # 白名单默认包含 https://ty66666.cloud
    with TestClient(app) as c:
        r = c.get("/api/config", headers={"Origin": "https://ty66666.cloud"})
        assert r.status_code == 401
        assert r.headers.get("access-control-allow-origin") == "https://ty66666.cloud"


# ---------- CORS 白名单（非 *） ----------

def test_cors_rejects_unknown_origin(monkeypatch):
    with TestClient(app) as c:
        r = c.get("/api/health", headers={"Origin": "https://evil.example.com"})
        assert r.headers.get("access-control-allow-origin") is None


def test_cors_origin_from_env(monkeypatch):
    # 模块级配置在 import 时计算，此测试仅验证 _cors_origins 解析逻辑
    monkeypatch.setenv("VIDEO_CORS_ORIGINS", "https://a.example.com, https://b.example.com/")
    assert security  # noqa
    from backend.main import _cors_origins
    assert _cors_origins() == ["https://a.example.com", "https://b.example.com"]


# ---------- base_url 白名单 ----------

def test_validate_base_url_allows_official_hosts():
    ok, _ = security.validate_base_url("seedance", "https://ark.cn-beijing.volces.com/api/v3")
    assert ok
    ok, _ = security.validate_base_url("runway", "https://api.dev.runwayml.com/v1")
    assert ok
    ok, _ = security.validate_base_url("kling", "https://api.klingai.com/v1")
    assert ok
    ok, _ = security.validate_base_url("runway", "")  # 空 = 用默认地址
    assert ok


@pytest.mark.parametrize("provider,url", [
    ("seedance", "https://evil.example.com/api/v3"),
    ("runway", "http://api.dev.runwayml.com/v1"),          # 非回环 http 不允许
    ("seedance", "file:///etc/passwd"),
    ("seedance", "https://user:pass@ark.cn-beijing.volces.com/api/v3"),
    ("mock", "https://anything.example.com"),
])
def test_validate_base_url_rejects(provider, url):
    ok, msg = security.validate_base_url(provider, url)
    assert not ok, msg


def test_validate_base_url_env_extra_host(monkeypatch):
    monkeypatch.setenv("VIDEO_ALLOWED_BASE_HOSTS", "proxy.example.com")
    ok, _ = security.validate_base_url("seedance", "https://proxy.example.com/api/v3")
    assert ok
    monkeypatch.setenv("VIDEO_ALLOWED_BASE_HOSTS", "")
    ok, _ = security.validate_base_url("seedance", "https://proxy.example.com/api/v3")
    assert not ok


def test_resolve_base_url_falls_back_to_empty(monkeypatch):
    assert security.resolve_base_url("seedance", "https://evil.example.com/api/v3") == ""
    assert security.resolve_base_url("seedance", "https://ark.cn-beijing.volces.com/api/v3/") == \
        "https://ark.cn-beijing.volces.com/api/v3"


def test_save_config_rejects_unknown_provider_and_bad_base_url(client):
    r = client.post("/api/config", json={"provider": "unknown-x", "api_key": "k"})
    assert r.status_code == 400
    r = client.post("/api/config", json={"provider": "seedance", "base_url": "https://evil.example.com/v3"})
    assert r.status_code == 400
    assert "白名单" in r.json()["detail"] or "官方域名" in r.json()["detail"]


def test_generate_ignores_poisoned_base_url_in_db(client, monkeypatch):
    """即使数据库里的 base_url 被改坏，构造适配器时也应回退到默认地址（不发往恶意域名）。"""
    import backend.routers.generate as gen_mod

    db = SessionLocal()
    try:
        cfg = db.query(ApiConfig).filter(ApiConfig.provider == "seedance").first()
        orig_base_url = cfg.base_url
        cfg.base_url = "https://evil.example.com/v3"
        cfg.api_key = security.encrypt_secret("ark-real-key")
        db.commit()
    finally:
        db.close()

    captured = {}

    class SpyAdapter:
        def preflight(self):
            return ""

        def generate(self, prompt, model="", params=None):
            from backend.adapters.base import VideoGenerationResult
            return VideoGenerationResult(task_id="t-1", status="processing")

    def fake_get_adapter(provider, api_key, base_url=""):
        captured["base_url"] = base_url
        captured["api_key"] = api_key
        return SpyAdapter()

    monkeypatch.setattr(gen_mod, "get_adapter", fake_get_adapter)
    try:
        r = client.post("/api/generate", json={"prompt": "x", "provider": "seedance"})
        assert r.status_code == 200
        assert captured["base_url"] == ""            # 非法地址被丢弃 -> 适配器用默认官方地址
        assert captured["api_key"] == "ark-real-key"  # 解密后的真实 Key
    finally:
        db = SessionLocal()
        try:
            cfg = db.query(ApiConfig).filter(ApiConfig.provider == "seedance").first()
            cfg.base_url = orig_base_url
            db.commit()
        finally:
            db.close()


# ---------- API Key 加密 ----------

def test_api_key_encrypted_at_rest_and_masked_in_api(client):
    r = client.post("/api/config", json={"provider": "runway", "api_key": "key_secret_123456"})
    assert r.status_code == 200
    # 落库是密文
    db = SessionLocal()
    try:
        cfg = db.query(ApiConfig).filter(ApiConfig.provider == "runway").first()
        assert cfg.api_key.startswith(security.ENC_PREFIX)
        assert "key_secret_123456" not in cfg.api_key
    finally:
        db.close()
    # 接口只回显脱敏值
    configs = client.get("/api/config").json()
    runway = next(c for c in configs if c["provider"] == "runway")
    assert "key_secret_123456" not in runway["api_key_masked"]
    assert runway["api_key_masked"].startswith("key_")


def test_decrypt_legacy_plaintext_key():
    assert security.decrypt_secret("plain-old-key") == "plain-old-key"
    assert security.decrypt_secret("") == ""
    enc = security.encrypt_secret("abc123")
    assert enc.startswith(security.ENC_PREFIX)
    assert security.decrypt_secret(enc) == "abc123"
    # 重复加密幂等
    assert security.encrypt_secret(enc) == enc


def test_env_api_key_takes_priority_over_db(monkeypatch, client):
    monkeypatch.setenv("SEEDANCE_API_KEY", "ark-env-key")
    cfg = type("Cfg", (), {"api_key": security.encrypt_secret("ark-db-key")})()
    assert security.resolve_api_key("seedance", cfg) == "ark-env-key"
    monkeypatch.delenv("SEEDANCE_API_KEY")
    assert security.resolve_api_key("seedance", cfg) == "ark-db-key"
