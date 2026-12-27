# init.md — 项目基础认知与约束文件

> 本文件是后续所有 Agent 任务的"项目基础认知与约束文件"。动手改代码前先读本文件。
> 生成时间：2026-10-27（基于 main 分支 `10f6a85`）。

---

## 1. 项目概述

**做什么**：错题本系统（MistakeBook）——面向小学生（3-5 年级，上海五四学制教材）的综合性智能学习平台。核心是错题收录与管理（文本/图片录入、分类、搜索、掌握状态跟踪），并扩展了知识总结、数学专项、音标学习、学习方法、AI 资讯、拓展实践等学习模块，以及三个 AI 服务：本地知识库（RAG）、智能客服、AI 代码助手。

**核心价值**：
- 便捷记录错题（文本 + 图片上传）→ 系统化管理（学科/标签/难度/掌握状态）→ 高效复习
- 多端覆盖：Web（React）+ 微信小程序
- AI 能力：知识库 RAG 问答、智能客服（AI 自动回复 + 转人工）、多角色代码助手

**当前状态**：
- 主系统（错题管理、用户系统、Web 端、小程序）已上线：https://ty66666.cloud/（腾讯云 122.51.45.199 + Nginx，Web 前端部署在 Vercel）
- 知识库服务已通过手工测试（见 `docs/knowledge-base-test-report.md`，32 项全绿）
- 智能客服已完成多轮迭代（SSE 流式、转人工、客服工作台、文件/语音传输，见 git log）
- 代码助手（code-assistant + agent-service）已部署到 https://code.ty66666.cloud
- **主系统自动化测试为零**（backend/src/test 为空），Python 侧仅有 1 个集成脚本

---

## 2. 技术栈与运行环境

### 语言/框架（按子系统）
| 子系统 | 语言/框架 | 关键依赖 |
|---|---|---|
| backend | Java 23 + Spring Boot 3.2.5 | Spring Data JPA、Spring Data Redis、Spring Data MongoDB、jjwt 0.12.5、Knife4j 4.3.0、Lombok、MapStruct（未使用）、mysql-connector-j、h2（未配置）、spring-security-crypto |
| frontend | React 18 + TypeScript + Vite 5 | Ant Design 5、React Router v6、Axios、Zustand、dayjs、html2canvas/jspdf、react-markdown、react-dropzone |
| code-assistant | React 19 + TypeScript + Vite 8 | Ant Design 5 + Pro Components、Axios、oxlint |
| miniapp | 微信原生小程序 | Vant Weapp（**仓库内未安装**，见 §8） |
| knowledge-base | Python 3.11 + FastAPI | chromadb、sentence-transformers、langchain、paddleocr/paddlepaddle、openai-whisper、unstructured 全家桶、pymysql、httpx（依赖很重，数 GB） |
| customer-service | Python 3.11 + FastAPI | fastapi、uvicorn、pymysql、httpx、pydantic（仅 5 项） |
| agent-service | Python 3.11 + FastAPI | httpx 直调 OpenAI 兼容 API（声明了 agentscope 但**实际未使用**）、python-dotenv |

### 运行环境（本机已验证）
- JDK 23（Zulu 23.0.2）✓、Maven 3.8.7 ✓（仓库无 mvnw，必须用系统 mvn）
- Node.js 24 / npm 11 ✓（要求 18+）
- Python 3.11.15 ✓
- 运行期外部服务（指向公网 122.51.45.199）：**MySQL 8（必须）**、**Redis（必须，登录 token）**、MongoDB（仅 StudyLog）、公网 LLM API（MiMo / DashScope，Python 服务必需）
- 部署：Nginx 反向代理（`/kb-api/`→:8001、`/cs-api/`→:8002、code-assistant 静态站）、systemd（knowledge-base.service）

### 服务端口一览
| 服务 | 端口 | 备注 |
|---|---|---|
| backend (Spring Boot) | 9999 | API + Knife4j 文档 `/doc.html` |
| frontend (vite dev) | 3000 | 代理 /api、/uploads → 127.0.0.1:9999 |
| knowledge-base (uvicorn) | 8001 | Nginx 映射 /kb-api/ |
| customer-service (uvicorn) | 8002 | Nginx 映射 /cs-api/ |
| agent-service (uvicorn) | 8000 | code-assistant 的后端，前端 vite 代理 /api → 8000 |

---

## 3. 目录结构与模块职责

```
mistake-book/
├── README.md / PRD.md              # 产品介绍 / 需求文档（PRD 含部分与现状不符，以代码为准）
├── deploy-code-assistant.sh        # 一键部署 code-assistant + agent-service（硬编码绝对路径）
├── backend/                        # Java 主后端（错题本核心）
│   ├── pom.xml
│   └── src/main/java/com/mistakebook/
│       ├── MistakeBookApplication.java   # 启动类（@EnableScheduling）
│       ├── config/        # CorsConfig、Knife4jConfig、RedisConfig、ResourceConfig(/uploads/**)、
│       │                  # StorageProperties、WebMvcConfig(JwtAuthInterceptor 注册 + 白名单)
│       ├── controller/    # 11 个：Auth(/api/auth)、Mistake(/api/mistakes)、Image(/api/images)、
│       │                  # Tag、Knowledge、AiNews、AiResources、Performance、RewardPunishment、
│       │                  # Test(/api/test/** 免鉴权)、Hello
│       ├── service/       # MistakeService/PerformanceService/UserService + impl/；AiNewsService 无接口
│       ├── repository/    # 9 个 JPA/Mongo Repository（StudyLogRepository 走 Mongo）
│       ├── entity/        # Mistake(t_mistake)、MistakeImage、User、Tag、Performance*、RewardPunishment、StudyLog
│       ├── dto/           # Login/Register/UserResponse、MistakeRequest/Response
│       ├── exception/     # GlobalExceptionHandler（@RestControllerAdvice）
│       ├── interceptor/   # JwtAuthInterceptor（Bearer → JwtUtil → Redis 校验 → UserContext ThreadLocal）
│       ├── job/           # ScheduledTasks（dailyCleanup 是 TODO 空实现）
│       └── util/          # JwtUtil、PasswordUtil、RedisService、Result<T>、UserContext
├── frontend/                       # React Web 主前端
│   ├── src/api/           # auth.ts、mistake.ts、image.ts、knowledge.ts（业务 API 封装）
│   ├── src/utils/         # request.ts（主 API，/api，失败重试 3 次，401 跳登录）、
│   │                      # kbRequest.ts（/kb-api，timeout 300s）、csRequest.ts（/cs-api）、crypto.ts（密码 Base64）
│   ├── src/context/       # AuthContext.tsx（登录态；注意 contexts/ 是空目录）
│   ├── src/pages/         # 18 个页面/目录（Dashboard、MistakeList/Form/Detail、Search、
│   │                      # knowledge-summary、knowledge-base、customer-service、agent-workbench、
│   │                      # math-special、phonetic-*、ai-tech、learning-methods、extended-practice、performance…）
│   ├── src/components/    # common/ layout/ mistake/
│   ├── src/types/index.ts # Mistake、ImageInfo、MistakeForm、ApiResponse 等类型
│   ├── public/knowledge/  # 知识总结静态 HTML（grade1~5 上下学期）
│   └── tests/             # 空目录（无测试）
├── miniapp/                        # 微信小程序（原生）
│   ├── app.js             # globalData.baseUrl = https://ty66666.cloud（注释切换 dev）
│   ├── app.json           # 12 页面、4 个 tabBar（dashboard/mistake-list/search/mistake-form）
│   ├── pages/             # mistake-*（核心）、login/register、dashboard、search，其余 5 个内容页为硬编码 mock
│   └── utils/request.js   # wx.request Promise 封装，自动注入 Bearer token，401 跳登录
├── knowledge-base/                 # Python RAG 知识库服务 (:8001)
│   ├── main.py            # FastAPI + lifespan，路由前缀 /api/kb/*
│   ├── api/               # document_api（上传/解析入库）、search_api（语义/关键词/混合）、chat_api（RAG 问答）、category_api
│   ├── services/          # rag_engine（LLMClient→MiMo）、vector_store（ChromaDB+自定义 embedding）、
│   │                      # embedding_service（SentenceTransformer 单例）、document_processor（多格式解析+分块）
│   ├── config/settings.py # pydantic-settings + .env
│   ├── utils/database.py  # pymysql 直连 MySQL（注意：绕过了 settings.MYSQL_URL）
│   └── start.sh / knowledge-base.service / nginx-kb.conf / monitor.sh
├── customer-service/               # Python 智能客服服务 (:8002)
│   ├── main.py            # FastAPI，路由前缀 /api/cs/*
│   ├── config.py          # 全部硬编码常量（含 MySQL 密码与 LLM key，⚠ 见 §8）
│   ├── api/               # chat_api（会话/转人工/工作台/目录）、chat_stream（SSE）、file_api
│   ├── services/          # chat_engine（RAG+FAQ 缓存）、intent_service（关键词意图）、cache_service、
│   │                      # session/message/directory_service
│   ├── utils/database.py  # pymysql + init_db() 自动建库建表
│   ├── tests/test_full_flow.py  # httpx 集成脚本（非 pytest！）
│   └── frontend/          # CustomerServiceWidget.tsx、AgentWorkbench.tsx、index-standalone.html
├── agent-service/                  # Python AI 代码助手服务 (:8000)
│   └── main.py            # 单文件 FastAPI，自研 SimpleAgent（5 角色：analyst/coder/reviewer/tester/debugger），
│                          # 端点 /api/analyze|generate|review|test|debug|chat|pipeline|clear-history
├── code-assistant/                 # 代码助手前端（React 19 + Vite 8，单页 CodeAssistant.tsx）
└── docs/                           # 设计/需求/测试文档（见 §8 文档不一致问题）
    ├── 技术设计文档.md（主设计）、TECHNICAL_ARCHITECTURE_ANALYSIS.md（逆向分析，最贴近现状）
    ├── knowledge-base-{requirements,design,questions,test-report}.md
    ├── ai-customer-service-{prd,design,api}.md
    └── 项目介绍PPT.html
```

---

## 4. 构建 / 运行 / 测试命令

### backend（✅ 已验证：`mvn -o compile`、`mvn -o test` 均 BUILD SUCCESS）
```bash
cd backend
mvn compile                  # ✅ 已验证（离线可编译）
mvn test                     # ✅ 已验证 —— 但零测试，直接通过
mvn package -DskipTests      # ✅ 编译链路已验证（target/mistake-book-1.0.0.jar 已存在）
mvn spring-boot:run          # ⚠ 未验证 —— 需 MySQL + Redis（+MongoDB）可达，见 §2
java -jar target/mistake-book-1.0.0.jar   # ⚠ 未验证（同上）
# 访问：http://localhost:9999  文档：http://localhost:9999/doc.html
```

### frontend（✅ 已验证：`npm run build` 成功）
```bash
cd frontend
npm install                  # ⚠ 未验证（需网络；node_modules 已存在）
npm run dev                  # ⚠ 未验证（vite，端口 3000，代理 /api→9999）
npm run build                # ✅ 已验证（vite build，约 7s）
npm run preview              # ⚠ 未验证
```

### code-assistant（✅ 已验证：`npm run build` 成功，tsc + vite）
```bash
cd code-assistant
npm run dev                  # ⚠ 未验证（vite，代理 /api→127.0.0.1:8000）
npm run build                # ✅ 已验证（tsc -b && vite build；有 chunk>500kB 警告，可忽略）
npm run lint                 # ⚠ 未验证（oxlint）
```

### knowledge-base
```bash
cd knowledge-base
python3 -m venv .venv && source .venv/bin/activate && pip install -r requirements.txt   # ⚠ 未验证（需网络，依赖极重）
export HF_ENDPOINT=https://hf-mirror.com    # 下载 embedding 模型必需
bash start.sh               # ⚠ 未验证（= uvicorn main:app --host 0.0.0.0 --port 8001 --workers 1）
```

### customer-service
```bash
cd customer-service
python3 -m venv .venv && source .venv/bin/activate && pip install -r requirements.txt   # ⚠ 未验证
uvicorn main:app --host 0.0.0.0 --port 8002   # ⚠ 未验证（无 start.sh，手动启动）
python tests/test_full_flow.py   # ⚠ 未验证（集成脚本；需 :8002 服务 + MySQL + :8001 kb + 公网 LLM）
# ⚠ 不要用 pytest 跑 tests/ —— test_full_flow.py 的普通函数会被 pytest 误收集报 fixture 错误
```

### agent-service
```bash
cd agent-service
python3 -m venv venv && source venv/bin/activate && pip install -r requirements.txt   # ⚠ 未验证（注意 venv 目录名无点）
cp .env.example .env   # 并填入 OPENAI_API_KEY / DASHSCOPE_API_KEY
bash start.sh          # ⚠ 未验证（= python main.py，端口 8000）
```

### 一键部署（生产）
```bash
bash deploy-code-assistant.sh   # ⚠ 未验证：起 agent-service(:8000) + 构建 code-assistant + 发布到
                                # /var/www/code-assistant + reload nginx，访问 https://code.ty66666.cloud
```

### miniapp
无命令行构建。微信开发者工具导入 `miniapp/` → 配置 appid/baseUrl → 编译运行。⚠ 运行前需 `npm i @vant/weapp` 并在开发者工具「构建 npm」（见 §8）。

---

## 5. 代码规范与约定

### backend（Java）
- **分层**：controller → service（接口 + impl）→ repository；entity 与 dto 分离，手写转换（MapStruct 声明了但没用）。
- **统一响应**：`util/Result<T>`（`code/message/data/timestamp`，code=200 成功），用 `Result.success()/success(data)/error(msg)`。**不要引入新的响应包装**。
- **异常**：业务抛 `RuntimeException("中文消息")`，由 `GlobalExceptionHandler` 统一转 Result（400/500）；无自定义异常体系（保持现状）。
- **注入**：`@RequiredArgsConstructor` 构造注入为主；Lombok `@Data`（entity/dto）、`@Slf4j`（controller/service/job）。
- **日志**：`@Slf4j` + 中文消息 + 占位符风格 `log.info("创建错题请求: userId={}, title={}", ...)`；失败 log.error 带堆栈。
- **当前用户**：controller 层 `UserContext.getCurrentUserId()`（ThreadLocal，拦截器填充）传入 service。
- **路径**：REST `/api/{资源}`；分页参数 `page`（**从 1 开始**）+ `size`，内部 `PageRequest.of(page-1, ...)`，直接返回 Spring `Page<T>`（前端按 `{content,totalElements}` 消费）。
- **DB**：表名 `t_` 前缀，列 `@Column(name="snake_case")`，时间字段 `@CreationTimestamp/@UpdateTimestamp`。
- **API 文档**：Knife4j 注解 `@Tag/@Operation` 必须同步维护。

### frontend（React/TS）
- `tsconfig strict: true`（noUnusedLocals/Parameters 开启）；路径别名 `@/` → `src/`。
- API 调用走 `src/api/*` + `src/utils/request.ts`（统一 `ApiResponse<T>`）；新服务用对应实例（kbRequest/csRequest），拦截器自动带 `Bearer` token（localStorage `mistake_book_token`）。
- 页面组件在 `src/pages/`，受保护路由在 `App.tsx` 用 `ProtectedRoute` 包裹；登录态用 `context/AuthContext.tsx`。
- 样式：AntD 5 组件 + `src/styles/`；类型定义集中在 `src/types/index.ts`。

### code-assistant
- 单页应用（`src/pages/CodeAssistant.tsx`），lint 用 oxlint（`npm run lint`）；API_BASE=`/api`（vite 代理到 :8000）。

### Python 三服务
- 命名：snake_case（函数/变量）、PascalCase（类）、UPPER_CASE（常量）；模块头中文 docstring；普遍类型标注。
- 端点一律 `async def`；外部 HTTP 用 `httpx.AsyncClient`（模块级连接池复用）；耗时任务 `threading.Thread(daemon=True)`。
- 错误处理：`HTTPException(status_code=...)`；`httpx.TimeoutException → 504`。
- 日志：标准 logging，格式 `"%(asctime)s %(levelname)s [%(name)s] %(message)s"`，消息带 emoji 前缀；kb 用 RotatingFileHandler 写 `./logs/kb.log`。
- 数据库：**MySQL + pymysql**（不是 SQLite），固定模式 `get_connection()` + `@contextmanager get_db()` + DictCursor + autocommit。
- 配置风格不统一（kb=pydantic-settings+.env / cs=config.py 硬编码 / agent=os.getenv+dotenv），改配置时沿用该服务现有风格。

### miniapp
- 页面四件套 `pages/<kebab>/<name>.js/.json/.wxml/.wxss`；事件 `onXxx/handleXxx/goXxx/loadXxx` 前缀；data 驼峰。
- 请求一律走 `utils/request.js`（自动注入 token、401 跳登录）；响应约定 `{code:200,message,data}`；登录守卫 `if (!app.checkLogin()) return;`。
- 主题色 `#1890ff`；辅助映射函数（getSubjectName 等）目前各页面重复定义（未抽公共 util，跟随现状）。

---

## 6. 项目约束

> 用户附加约束：**无**（本节其余约束均从代码/文档/部署方式推断）。

### 绝对不要
1. **不要提交/轮换/删除真实密钥，但也不要新增硬编码密钥**：`backend/application.yml`（MySQL root 密码、Redis 密码、JWT secret）、`customer-service/config.py`（MySQL 密码、LLM API key）、`knowledge-base/utils/database.py`（MySQL 密码）、各 `.env` 均含真实凭据。修改配置时改用环境变量注入，**不要把新密钥写进仓库**（根 .gitignore 已忽略 `*.env`）。
2. **不要动生产端口/路径契约**：:9999/:3000/:8000/:8001/:8002、`/api/**`、`/kb-api/`、`/cs-api/`、统一响应 `{code,message,data,timestamp}`、分页 `{content,totalElements}`、token localStorage key `mistake_book_token` —— Web/小程序/Nginx 三方依赖这些约定。
3. **不要改动 `customer-service/tests/test_full_flow.py` 的调用方式**（它是 httpx 脚本而非 pytest；也不要往 customer-service/tests 加 pytest 风格用例而不做收集隔离）。
4. **不要执行破坏性操作**：删除文件、`git reset --hard`、覆盖性重定向；仓库工作区已有大量 venv/__pycache__ 的 D 状态脏文件（见 §8），清理属独立任务、需用户确认。
5. **不要在本仓库内安装依赖/访问网络**，除非任务明确要求。

### 必须遵守
6. **改 API 必须同步**：后端接口变更 → 同步 `frontend/src/api/*` 与 `miniapp/utils` 调用方、Knife4j 注解、相关 docs（尤其 `docs/ai-customer-service-api.md` 是对外 API 文档）。
7. **测试基线**：backend 目前零测试，新增代码建议补 `@WebMvcTest`/`@DataJpaTest`（H2 已在 classpath，另建 `application-test.yml` 用 `jdbc:h2:mem`，Redis 用 mock，**不要连生产 MySQL/Redis 跑测试**）；Python 新测试若用 pytest，必须与 `test_full_flow.py` 隔离（如放新目录）。
8. **风格一致性**：新 Java 代码沿用 `Result<T>` + Lombok + 分层；新 Python 代码沿用该服务现有配置/日志/DB 模式；不要跨服务重构。
9. **Java 23 / Spring Boot 3.2.5 / React 18（frontend）/ React 19（code-assistant）版本基线**，升级需用户确认。
10. **提交约定**（从 git log 归纳）：commit message 用中文、`feat:/fix:/docs:` 前缀风格（如 `feat: SSE流式响应 - 用户秒见第一个字`）；分支 `main`。
11. **部署路径硬编码**：`start.sh`、`knowledge-base.service`、`deploy-code-assistant.sh` 均写死 `/home/ubuntu/workplace/mistake-book/...`，改动部署脚本时保留该路径或同步全部引用。

---

## 7. 常见任务工作流建议

### 加功能（backend）
1. entity（`t_` 表、snake_case 列）→ repository → service 接口 + impl → controller（`/api/{资源}`，Knife4j 注解）→ dto 手写转换。
2. 需要登录态的接口会自动被 `JwtAuthInterceptor` 拦截（白名单在 `WebMvcConfig`），前端 `src/api/` 加对应调用 + `src/types/` 加类型。
3. `cd backend && mvn compile` 验证；补测试优先用 `@WebMvcTest` + mock service。
4. 若影响小程序：同步 `miniapp/pages` 与 `utils/request.js` 调用。

### 加功能（frontend）
1. `src/types/index.ts` 加类型 → `src/api/*` 加请求 → `src/pages/` 加/改页面 → `App.tsx` 注册路由（ProtectedRoute）。
2. `npm run build` 验证（✅ 已验证可用）。

### 加功能（Python 服务）
1. 沿用该服务的配置/DB/日志模式加 api + services 模块，路由挂到 main.py 对应前缀下。
2. 本地 `uvicorn main:app --port <800x>` 起服务后用 curl/httpx 验证；涉及 LLM 的路径注意超时与容错（参考 `chat_engine.py` 的重试/FAQ 降级）。

### 修 bug
1. 先定位是哪个子系统（端口判断：9999=backend、8000=agent、8001=kb、8002=cs、3000=frontend dev）。
2. 读相关模块（用 `grep` 按 API 路径/函数名搜），理解上下游契约（§6 第 6 条）。
3. 修复后按 §4 对应命令验证；backend 至少 `mvn compile`，frontend 至少 `npm run build`。

### 写测试
- backend：`backend/src/test/java/com/mistakebook/` 建测试类（JUnit 5 + Mockito，来自 spring-boot-starter-test），`mvn test` 运行；禁连真实外部服务。
- customer-service：目前只有 `python tests/test_full_flow.py`（需全链路）；新增 pytest 用例请放独立文件并确认不与该脚本互相干扰。
- 前端：两个前端均无测试设施；新增需先引入 vitest（属新增依赖，需用户确认）。

---

## 8. 已知注意事项（技术债 / 坑）

### 安全
1. **硬编码密钥已入库**：`backend/application.yml:10,29,44`（MySQL/Redis/JWT，公网 IP）、`customer-service/config.py:10,15`（MySQL 密码 + LLM key）、`knowledge-base/utils/database.py:17`（MySQL 密码）；`util/JwtUtil.java` 还有 fallback 默认 secret。建议改环境变量并轮换（待确认）。
2. 免鉴权面偏大：`/api/test/**`（暴露系统信息）、`/api/ai-news/**`、`/api/ai-resources/**` 不需 token。
3. `backend/application.yml`：`ddl-auto: update` + `show-sql: true` + DEBUG 日志直连生产库。

### 仓库卫生
4. **venv/__pycache__ 被 git 跟踪**：`agent-service/venv/`、`customer-service/.venv/`、若干 `.pyc` 是 tracked 文件（git status 大量 D 条目）；根 .gitignore 未覆盖 venv/__pycache__/uploads。
5. 垃圾/运行时文件在树中：`backend/` 根下 8 个中文命名 jpg、`backend/data|logs|uploads|target/`（已被 .gitignore 忽略但可能历史上提交过）、`customer-service/uploads/` 样例文件、`frontend/.vercel/`。
6. `.env`（kb、agent）含真实密钥在工作区（已被 `*.env` 忽略，勿提交）。

### 代码问题
7. **agent-service 的 AgentScope 是空头支票**：requirements 声明 `agentscope` 但代码零 import，实际是自研 `SimpleAgent` + httpx 直调 OpenAI 兼容接口——涉及"AgentScope"的任务按实际实现处理。
8. **MapStruct 死依赖**（pom.xml 声明 + processor 配置，代码未用）；DTO 转换全手写。
9. backend `ScheduledTasks.dailyCleanup` 是 TODO 空实现；`AiNewsService` 是内存假数据定时刷新。
10. `JwtAuthInterceptor.sendError` 手工拼 JSON 字符串（message 含引号会破坏 JSON）。
11. `ImageController` 内联文件 IO 未走 service 层（与分层风格不一致）；上传目录相对路径 `./uploads` 随启动目录漂移。
12. kb 的 `utils/database.py` 绕过 `settings.MYSQL_URL` 自带硬编码连接，两处配置可能不一致；kb requirements 含未使用依赖（motor/redis/sqlalchemy）。

### 前端/小程序
13. **miniapp Vant 依赖缺失**：5 个页面引用 `@vant/weapp` 但仓库无 package.json/miniprogram_npm，且 `project.config.json` `nodeModules:false`——需 `npm i @vant/weapp` + 开发者工具「构建 npm」才能渲染。
14. **接口不一致（待确认）**：miniapp 用 `GET /api/mistakes/:id/status` 改状态，docs 记录是 `PUT`；miniapp tags 提交逗号串、读取时假设数组（`mistake.tags.join(',')`）；miniapp README 页面清单（7 页）与 app.json（12 页）不符。
15. miniapp 环境切换靠注释（app.js baseUrl）；`request.js` upload 在 token 为空时发 `Bearer null`，`JSON.parse(res.data)` 无保护；dashboard 拉 `size=1000` 全量前端统计。
16. 5 个小程序内容页（math-special/phonetic-*/ai-tech/learning-methods）为硬编码 mock，ai-tech 数据停在 2024-01，playWord 无真实 TTS。
17. frontend `src/contexts/` 是空目录（真正用的是 `src/context/`）；`frontend/tests/`、`knowledge-base/sql/`、`frontend/src/hooks/` 为空目录。
18. frontend `vercel.json` 把 `/api` rewrite 到 cpolar 临时隧道地址（易失效，待确认）；`typescript: ^7.0.2`（frontend）与 `~6.0.2`（code-assistant）版本怪异，疑似笔误但构建通过。

### 部署/文档
19. 部署脚本硬编码绝对路径；`pkill -f "python main.py"` 可能误杀其它项目进程；`knowledge-base.service` 里 Restart/RestartSec 重复声明。
20. **文档与实现有出入**（以代码为准）：`docs/knowledge-base-questions.md` 说元数据库 SQLite，实际 MySQL；`knowledge-base-test-report.md` 标题 17 个 API 实列 21 个；`技术设计文档.md:162` SSL 证书标注有效期至 2026-09-10（**可能已过期，待确认**）；PRD 中 OCR/复习计划/数据导出等为规划功能，未实现。
21. `docs/TECHNICAL_ARCHITECTURE_ANALYSIS.md` 是最贴近现状的架构文档，读代码前可先看它；`docs/项目介绍PPT.html` 为汇报材料。

### 测试债
22. backend 零测试；三个 Python 服务无 pytest 设施；`customer-service/tests/test_full_flow.py` 是唯一自动化验证但依赖全链路（服务 + MySQL + 公网 LLM）。

<!-- coding-agent-init: 2026-10-27T14:13:09+00:00 fingerprint=6a7f9f068afa -->
