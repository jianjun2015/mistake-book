"""
智能客服配置
"""
import os

# 数据库
MYSQL_HOST = "localhost"
MYSQL_PORT = 3306
MYSQL_USER = "root"
MYSQL_PASSWORD = "Admin@2026!Mysql"
MYSQL_DB = "customer_service"

# LLM —— 优先火山方舟 Coding 套餐（实测可用），失败可回退 MiMo
# 通过环境变量 ARK_API_KEY 注入，不把密钥写死在仓库里
LLM_BASE_URL = os.environ.get("CS_LLM_BASE_URL", "https://ark.cn-beijing.volces.com/api/coding/v3")
LLM_API_KEY = os.environ.get("ARK_API_KEY", os.environ.get("CS_LLM_API_KEY", ""))
LLM_MODEL = os.environ.get("CS_LLM_MODEL", "doubao-seed-2.1-pro")

# 备用（MiMo）—— 主通道不可用时使用
LLM_FALLBACK_BASE_URL = os.environ.get("CS_LLM_FALLBACK_BASE_URL", "https://token-plan-cn.xiaomimimo.com/v1")
LLM_FALLBACK_API_KEY = os.environ.get("XIAOMI_API_KEY", os.environ.get("MIMO_API_KEY", ""))
LLM_FALLBACK_MODEL = os.environ.get("CS_LLM_FALLBACK_MODEL", "mimo-v2.6-pro")

# 候选 LLM 通道（按顺序尝试，前一个失败自动降级到下一个）
LLM_CANDIDATES = [
    {"name": "火山方舟", "base_url": LLM_BASE_URL, "api_key": LLM_API_KEY, "model": LLM_MODEL},
    {"name": "小米MiMo", "base_url": LLM_FALLBACK_BASE_URL, "api_key": LLM_FALLBACK_API_KEY, "model": LLM_FALLBACK_MODEL},
]
LLM_CANDIDATES = [c for c in LLM_CANDIDATES if c["api_key"]]  # 过滤未配置 Key 的通道

# 知识库
KB_API_URL = "http://localhost:8001/api/kb"

# 服务
HOST = "0.0.0.0"
PORT = 8002

# 业务规则
SESSION_TIMEOUT_MINUTES = 30
MAX_SESSIONS_PER_AGENT = 10
AI_MAX_RETRIES = 2
FILE_MAX_SIZE = 10 * 1024 * 1024  # 10MB
