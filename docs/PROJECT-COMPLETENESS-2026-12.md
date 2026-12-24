# 错题本项目完整度分析报告

> 分析日期：2026-12-24 ｜ 分析方式：代码/服务/页面实测（非估算）

## 一、总体结论

| 维度 | 得分 | 说明 |
|------|:----:|------|
| 功能完整度 | **92%** | 16 个前端菜单全部可点通，0 个错误页 |
| 架构完整度 | **88%** | 7 个子模块，6 个正常，1 个废弃 |
| 测试覆盖度 | **60%** | 视频 53 个用例全绿；Java/前端 0 自动化测试 |
| 交付/运维度 | **75%** | 有 systemd + Nginx，缺证书自动续期与崩溃告警 |
| 文档完整度 | **85%** | 11 份 docs，缺 API 文档与运维手册 |
| **综合** | **83%** | 可用、可访问、有少量技术债 |

## 二、模块矩阵（实测）

| 模块 | 技术 | 代码量 | 服务 | 端口 | 线上 | 状态 |
|------|------|------:|------|-----:|:----:|------|
| 错题本后端 | Spring Boot 3.2 / Java 23 | 3,650 行，57 文件，11 Controller | mistake-book.service | 9999 | ✅ | 完好（曾停服 2 个月，已修复） |
| 错题本前端 | React 18 + TS + AntD 5 | 7,279 行，35 文件，18 页面 | 静态 | / | ✅ 200 | 完好 |
| 视频生成 | FastAPI + React | 5,317 行，38 文件 | video-generator.service | 8430 | ✅ | 53 测试通过 |
| 本地知识库 | FastAPI + ChromaDB | 20 文件 | knowledge-base.service | 8001 | ✅ | 检索实测 200 |
| 智能客服 | FastAPI | 15 文件 | customer-service.service | 8002 | ✅ | 会话 42 条 |
| 代码助手 | FastAPI(AgentScope) + 前端 | 601 行 | code-assistant.service | 8000 | ❌ | **停用**：inactive + disabled，无 Nginx 路由，无前端入口 |
| 微信小程序 | 原生 WXML | 2,326 行，27 文件 | — | — | ❌ | 代码完整，未上架/未联调 |

### 菜单/页面巡检（浏览器实测，16/16）
学习概览、错题列表、添加错题、搜索错题、知识总结、数学专项、学习方法、拓展实践、音标学习、音标练习、AI前沿技术、表现记录、本地知识库、智能客服、客服工作台 + `/agent-workbench` 直接路由 — **全部渲染正常，`.ant-result-error` / `.ant-alert-error` 命中数 0**。

## 三、真实可用性验证

| 检查 | 结果 |
|------|------|
| 前端首页 `https://ty66666.cloud/` | 200，标题「🐴 错题本 - 学生智能学习助手」 |
| 登录 admin | 成功，返回 JWT |
| `/api/mistakes` | 返回 13 条真实错题 |
| 知识库 `/kb-api/documents/` | 返回文档（牛顿三大运动定律等） |
| 知识库关键词检索 | 返回结果 |
| 客服工作台 | 总会话 42，满意度 5★ |
| 视频 `/video-api/health` | `{"status":"ok","version":"1.0.0"}` |
| 视频 pytest | 53 passed |
| 全部依赖（MySQL/Redis/Mongo/RabbitMQ） | 正常监听 |

## 四、卡点（影响"能否真用"）

### 🔴 P0 — 视频生成真实厂商不可用
`GET /api/config/diagnose` → `video_ready: false`（只有 mock_ready: true）

| 厂商 | 问题 |
|------|------|
| Runway | Key 格式错：必须 `key_` 开头，当前是 `api-****qn2E` |
| 可灵 Kling | Key 需 `AK:SK` 一对，当前不是 |
| Seedance | Key 格式对，但 8 个模型全部 `not_activated`（方舟控制台未开通） |

→ **结论：AI 润色/分镜（LLM 走方舟 Coding 套餐）可用；出视频只能用 Mock。**

### 🟡 P1 — 工程债
1. **Java 后端 0 自动化测试**（`backend/src/test` 为空）
2. **前端 0 自动化测试**（无 vitest/playwright）
3. **agent-service / code-assistant 停用**：`systemctl is-active` = inactive，unit disabled，Nginx 无路由 → 代码存在但功能不可达（601 行死代码）
4. **小程序未联调上架**（2,326 行，最后改动 2026-07-28）
5. **SSL 证书靠手工续期**：acme.sh 已续但 nginx 指向旧文件，12-09 过期导致全站 HTTPS 断链，今天才被手工发现修复 → 缺 deploy hook
6. **视频后端崩溃循环无告警**：systemd 重启 56 万次没人知道（端口被旧 nohup 进程占用）

### 🟢 P2 — 小问题
- `ScheduledTasks.java:20` 1 处 TODO（清理过期数据/临时文件）
- `.gitignore` 未忽略 `customer-service/.venv/` → 91 个测试文件来自 venv 噪声
- 仓库里混有 venv 与 `__pycache__`（大量 D 状态脏文件）
- mock 视频为外链，离线环境不可用
- Runway 返回的临时签名 URL 未转存，会过期

## 五、建议优先级

| 优先级 | 动作 | 收益 |
|:------:|------|------|
| P0 | 重新申请三家厂商 Key（或只用 Seedance 开通 1 个模型） | 真出视频 |
| P1 | 给 acme.sh 加 `--reloadcmd` 并 weekly cron 续期 | 不再断链 |
| P1 | 后端加 `RestartSec` + 失败告警（企业微信/飞书） | 不静默停服 |
| P1 | 给错题本后端补 5~10 个 Controller 集成测试 | 防回归 |
| P2 | 决策：code-assistant 上线路由 or 直接归档删除 | 去死代码 |
| P2 | 决策：小程序是否继续 | 明确范围 |
| P2 | 清 venv/__pycache__ 出仓库，补 .gitignore | 仓库干净 |

## 六、一句话总结

**功能面几乎齐了（16/16 页面实测可点、5 个服务在线、登录到数据全部通），完整度约 83%；最大缺口是"视频真实厂商 Key 全部无效"，其余是测试覆盖与运维告警两类工程债。**
