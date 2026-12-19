# 错题本系统部署文档

> 适用版本：v1.0.0（2026-12）
> 覆盖范围：后端 `backend/`（Spring Boot）、Web 前端 `frontend/`（Vite + React）、微信小程序 `miniapp/`
> 同仓库内的 `agent-service/`、`knowledge-base/`、`customer-service/`、`video-generator/`、`code-assistant/` 为独立子系统，本文仅在「第 9 节 同仓库其他服务」简述，不展开。

---

## 目录

1. [部署架构总览](#1-部署架构总览)
2. [环境要求与依赖服务](#2-环境要求与依赖服务)
3. [后端部署](#3-后端部署)
4. [Web 前端部署](#4-web-前端部署)
5. [Nginx 完整配置示例](#5-nginx-完整配置示例)
6. [HTTPS 证书](#6-https-证书)
7. [微信小程序发布](#7-微信小程序发布)
8. [上线检查清单](#8-上线检查清单)
9. [同仓库其他服务（简述）](#9-同仓库其他服务简述)
10. [运维与排障](#10-运维与排障)
11. [回滚方案](#11-回滚方案)
12. [常见问题 FAQ](#12-常见问题-faq)

---

## 1. 部署架构总览

```
                    ┌──────────────────────────────┐
   浏览器 / 小程序   │           Nginx :443          │
   ───────────────▶ │  ty66666.cloud                │
                    │  ├─ /             → 前端 dist  │
                    │  ├─ /api/         → :9999      │
                    │  ├─ /uploads/     → :9999      │
                    │  └─ /doc.html     → 仅测试环境  │
                    └──────────────┬───────────────┘
                                   │
                    ┌──────────────▼───────────────┐
                    │   Spring Boot 后端 :9999      │
                    │   mistake-book-1.0.0.jar      │
                    └───┬──────────┬──────────┬────┘
                        │          │          │
                 ┌──────▼───┐ ┌────▼─────┐ ┌──▼──────────┐
                 │ MySQL 8  │ │ Redis 7  │ │ 本地磁盘     │
                 │ :3306    │ │ :6379    │ │ backend/uploads│
                 └──────────┘ └──────────┘ └─────────────┘
```

要点：

- **后端只暴露一个端口 9999**，由 Nginx 统一反代；后端本身不需要对公网开放 9999。
- **图片存储在后端本机磁盘**（`UPLOAD_DIR`，默认 `backend/uploads`），Nginx 必须同时反代 `/uploads/`，否则线上图片 404。
- **接口文档默认关闭**：`DOCS_ENABLED=false`（默认）时 `/doc.html`、`/v3/api-docs`、`/webjars/**` 均返回 404；测试环境如需打开，设 `DOCS_ENABLED=true`。
- **CORS 白名单**：默认只允许 `http://localhost:5173,http://localhost:3000`。若前端与后端**不同源**（例如前端放 Vercel、后端在独立域名），必须把前端域名加入 `CORS_ALLOWED_ORIGINS`；同源部署（Nginx 统一反代，推荐）则无需配置。
- **单用户单会话**：登录 Token 存 Redis，过期时间与 JWT 一致（默认 7 天）；同一账号再次登录会使旧 Token 失效。
- **状态存储**：MySQL 存业务数据，Redis 存登录 Token、登录失败计数、知识疑难点；MongoDB 目前没有业务使用，可不部署（见 §2 说明）。

---

## 2. 环境要求与依赖服务

### 2.1 构建/运行环境

| 组件 | 版本要求 | 说明 |
|---|---|---|
| JDK | **23**（pom 中 `<java.version>23</java.version>`） | 需含 `java` 命令；亦可用 JDK 23 的 `jlink`/容器镜像 |
| Maven | 3.8+ | 只在构建机需要，运行 jar 不需要 |
| Node.js | 18+（实测 v24 可用） | 仅构建前端需要 |
| MySQL | 8.0+ | 数据库 `mistakebook`，字符集 `utf8mb4` |
| Redis | 6.2+ / 7.x | Token、限流计数、疑难点 |
| Nginx | 1.18+ | 静态资源 + 反向代理 + HTTPS |

> 服务器为 Ubuntu（与仓库内既有 systemd 样例 `User=ubuntu`、`/home/ubuntu/workplace/mistake-book` 一致）。

### 2.2 关于 MongoDB

- `backend/pom.xml` 仍引入 `spring-boot-starter-data-mongodb`，启动时会尝试连接 `MONGODB_URI`（默认 `mongodb://127.0.0.1:27017/mistakebook`）。
- 现有业务代码只有 `StudyLog` 实体/Repository 使用 Mongo，**无业务接口依赖**。
- 两种做法任选其一：
  - 不部署 Mongo：启动日志会打印连接失败告警，**不影响启动和业务**，但建议在 `application.yml` 中把 `spring.autoconfigure.exclude` 加入 `MongoAutoConfiguration`（或在环境变量里指向一个不可达地址并接受告警）。
  - 部署 Mongo：保留默认配置即可，无额外初始化。

### 2.3 数据库初始化

仓库**没有** SQL 初始化脚本，表结构由 JPA 自动创建（`JPA_DDL_AUTO` 默认 `update`，即启动时按实体补齐表/字段）。

```sql
-- 在 MySQL 中先手动创建库（只需一次）
CREATE DATABASE IF NOT EXISTS mistakebook
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER IF NOT EXISTS 'mistakebook'@'%' IDENTIFIED BY '请替换为强密码';
GRANT ALL PRIVILEGES ON mistakebook.* TO 'mistakebook'@'%';
FLUSH PRIVILEGES;
```

> 首次启动后 JPA 会建表：`t_user`、`t_mistake`、`t_mistake_image`（含新字段 `user_id`）等。
> **生产建议**：首次成功后把 `JPA_DDL_AUTO` 改为 `validate` 或 `none`，避免结构性变更由 Hibernate 自动执行。

### 2.4 Redis

```bash
# 仅作为数据服务使用，建议开启密码并只监听内网
dnf/apt install redis-server
# /etc/redis/redis.conf
#   bind 127.0.0.1
#   requirepass <强密码>
```

Redis 中会用到：`token:<userId>`、`login:fail:<username>`、`knowledge:doubt:<userId>:...`，以及知识疑难点（365 天过期）。

### 2.5 网络与端口

| 端口 | 服务 | 暴露范围 |
|---|---|---|
| 443/80 | Nginx | 公网 |
| 9999 | Spring Boot | 仅本机（Nginx 反代） |
| 3306 | MySQL | 仅内网/本机（**不要对公网开放**） |
| 6379 | Redis | 仅内网/本机（**不要对公网开放**） |
| 27017 | MongoDB | 仅内网/本机（如部署） |

---

## 3. 后端部署

### 3.1 环境变量清单（必配 / 可选）

配置全部通过环境变量注入（`application.yml` 只含占位符，无硬编码密钥）。

| 环境变量 | 必填 | 默认值 | 说明 |
|---|---|---|---|
| `MYSQL_HOST` | 是 | `127.0.0.1` | MySQL 地址 |
| `MYSQL_PORT` | 否 | `3306` | |
| `MYSQL_DATABASE` | 否 | `mistakebook` | |
| `MYSQL_USERNAME` | 否 | `root` | 建议专用账号 `mistakebook` |
| `MYSQL_PASSWORD` | **是** | 空 | 明文密码，部署脚本权限需 `600` |
| `REDIS_HOST` / `REDIS_PORT` | 是 | `127.0.0.1` / `6379` | |
| `REDIS_PASSWORD` | 视服务端 | 空 | 按 Redis 配置填写 |
| `MONGODB_URI` | 否 | `mongodb://127.0.0.1:27017/mistakebook` | 未部署 Mongo 可忽略 |
| `SERVER_PORT` | 否 | `9999` | |
| `JWT_SECRET` | **是** | 开发默认值 | 生产必须替换，**≥32 字符随机串** |
| `JWT_EXPIRATION` | 否 | `604800000` | 7 天，毫秒 |
| `SPRING_PROFILES_ACTIVE` | 否 | `local` | 生产可设 `prod`；`local` 会尝试读 `backend/config/application-local.yml`（生产机上不存在该文件即可，见 §3.2） |
| `CORS_ALLOWED_ORIGINS` | 视部署方式 | `http://localhost:5173,http://localhost:3000` | 同源部署可不改；跨域部署填前端域名，逗号分隔 |
| `DOCS_ENABLED` | 否 | `false` | 生产保持 `false`；测试环境可 `true` |
| `UPLOAD_DIR` | 否 | `./uploads` | 建议绝对路径，如 `/home/ubuntu/mistake-book/uploads` |
| `JPA_DDL_AUTO` | 否 | `update` | 首次启动用它建表；稳定后改 `validate` |
| `JPA_SHOW_SQL` | 否 | `false` | |
| `LOG_LEVEL` | 否 | `INFO` | 生产不建议 `DEBUG` |

生成 `JWT_SECRET` 示例：

```bash
openssl rand -base64 48 | tr -d '\n'
```

### 3.2 关于 `application-local.yml` 与 profile

- 仓库默认 profile 为 `local`（`SPRING_PROFILES_ACTIVE:local`），本地开发配置放在 `backend/config/application-local.yml`（Spring Boot 外部配置目录，已在 `.gitignore`，**不会被打进 jar**）。
- 生产环境两种做法都安全：
  1. `SPRING_PROFILES_ACTIVE=prod` 且使用环境变量（推荐）；或
  2. 保持默认 `local` 但生产机上不创建 `backend/config/application-local.yml`，仅靠环境变量。此时不会报错，所有变量有默认值（localhost / 空密码），**必须显式提供 `MYSQL_*`、`REDIS_*`、`JWT_SECRET`**，否则会连到错误地址。
- ⚠️ 我们已在打包验证中确认：`mvn clean package` 产出的 jar 内**不含** `application-local.yml`。**如果从旧工作区直接拷贝 jar，请先 `mvn clean`**，否则旧的 `target/classes` 残留会把本地密钥打进去。

### 3.3 构建

在构建机（或服务器）执行：

```bash
cd /home/ubuntu/workplace/mistake-book/backend
mvn clean package -DskipTests
# 产物：target/mistake-book-1.0.0.jar（约 71 MB，已含内嵌 Tomcat）
```

> 仓库目前没有单元测试，`-DskipTests` 仅为加速；若后续补测试可去掉。

### 3.4 运行（两种方式，任选其一）

#### 方式 A：systemd（推荐，支持开机自启与自动重启）

创建 `/etc/systemd/system/mistake-book.service`：

```ini
[Unit]
Description=Mistake Book Spring Boot Backend (port 9999)
After=network.target mysql.service redis-server.service
Wants=mysql.service redis-server.service

[Service]
Type=simple
User=ubuntu
WorkingDirectory=/home/ubuntu/workplace/mistake-book/backend
EnvironmentFile=/home/ubuntu/.config/mistake-book.env
ExecStart=/usr/bin/java -Xms256m -Xmx512m -jar /home/ubuntu/workplace/mistake-book/backend/target/mistake-book-1.0.0.jar
Restart=always
RestartSec=5
SuccessExitStatus=143
StandardOutput=append:/var/log/mistake-book.log
StandardError=append:/var/log/mistake-book.error.log

[Install]
WantedBy=multi-user.target
```

部署环境变量文件（权限 600）：

```bash
sudo tee /home/ubuntu/.config/mistake-book.env > /dev/null <<'EOF'
SPRING_PROFILES_ACTIVE=prod
MYSQL_HOST=127.0.0.1
MYSQL_PORT=3306
MYSQL_DATABASE=mistakebook
MYSQL_USERNAME=mistakebook
MYSQL_PASSWORD=请替换
REDIS_HOST=127.0.0.1
REDIS_PORT=6379
REDIS_PASSWORD=请替换
JWT_SECRET=请替换为至少32字符随机串
JWT_EXPIRATION=604800000
SERVER_PORT=9999
UPLOAD_DIR=/home/ubuntu/workplace/mistake-book/backend/uploads
CORS_ALLOWED_ORIGINS=https://ty66666.cloud
DOCS_ENABLED=false
JPA_DDL_AUTO=update
LOG_LEVEL=INFO
EOF
chmod 600 /home/ubuntu/.config/mistake-book.env
```

启动与查看：

```bash
sudo systemctl daemon-reload
sudo systemctl enable --now mistake-book
sudo systemctl status mistake-book
journalctl -u mistake-book -f        # 或 tail -f /var/log/mistake-book.log
```

> 注意：`ExecStart` 的 jar 路径需与你实际放置 jar 的路径一致（上例为 `backend/target/` 下的构建产物）；`WorkingDirectory` 是相对路径基准，所以 `UPLOAD_DIR` 仍建议写**绝对路径**。

#### 方式 B：nohup 手动运行（临时/测试）

```bash
cd /home/ubuntu/workplace/mistake-book/backend
set -a; . /home/ubuntu/.config/mistake-book.env; set +a
nohup java -jar target/mistake-book-1.0.0.jar > /var/log/mistake-book.log 2>&1 &
echo $! > /tmp/mistake-book.pid
```

### 3.5 启动自检

```bash
# 1. 进程/端口
ss -lntp | grep 9999

# 2. 日志应出现 Started MistakeBookApplication
grep "Started MistakeBookApplication" /var/log/mistake-book.log

# 3. 未登录访问受保护接口应 401（不是 500/404）
curl -s -o /dev/null -w "%{http_code}\n" http://127.0.0.1:9999/api/mistakes      # 期望 401

# 4. 文档关闭时（DOCS_ENABLED=false）应 404
curl -s -o /dev/null -w "%{http_code}\n" http://127.0.0.1:9999/doc.html          # 期望 404

# 5. 注册+登录闭环（用一次性用户名）
curl -s -X POST http://127.0.0.1:9999/api/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"username":"deploy_check","password":"Deploy1234","grade":3,"gender":1}'
curl -s -X POST http://127.0.0.1:9999/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"deploy_check","password":"Deploy1234"}' | head -c 200
```

### 3.6 升级与重启

```bash
cd /home/ubuntu/workplace/mistake-book
git pull
cd backend && mvn clean package -DskipTests
sudo systemctl restart mistake-book
sudo systemctl status mistake-book --no-pager
```

> 升级前先备份数据库（§10.3）。若本次发布包含表结构变更且 `JPA_DDL_AUTO=none/validate`，需手工执行 DDL 或临时切回 `update`。

### 3.7 上传目录权限

```bash
sudo mkdir -p /home/ubuntu/workplace/mistake-book/backend/uploads
sudo chown -R ubuntu:ubuntu /home/ubuntu/workplace/mistake-book/backend/uploads
```

- 后端进程用户（`ubuntu`）必须对该目录可读写。
- 仅允许 `JPG/PNG/GIF/WEBP` 上传（服务端按文件头校验），单个文件 ≤10MB、单请求 ≤50MB（见 `application.yml` 的 multipart 配置）。
- 目录需纳入备份计划（与数据库同等重要，图片文件与数据库记录是关联的）。

---

## 4. Web 前端部署

### 4.1 构建

```bash
cd /home/ubuntu/workplace/mistake-book/frontend
npm ci                # 或 npm install
npm run build         # 产物在 frontend/dist/
```

- 构建机需 Node 18+。构建产物约 1.5MB JS + `dist/knowledge/` 静态知识库 HTML（在 `frontend/public/`，会被 Vite 原样复制）。
- 前端接口基地址为**相对路径** `/api`（`src/utils/request.ts`），所以部署时推荐由同一个 Nginx 站点同时提供 `dist/` 与 `/api`、`/uploads` 反代（**同源部署**，无需配置 CORS）。
- 路由使用 `BrowserRouter`，Nginx 必须配置 `try_files ... /index.html`（见 §5），否则刷新子路由会 404。

### 4.2 Nginx 静态部署（推荐，与后端同机）

```bash
sudo mkdir -p /var/www/mistake-book
sudo rsync -a --delete frontend/dist/ /var/www/mistake-book/
sudo chown -R www-data:www-data /var/www/mistake-book
```

Nginx 配置见 §5。

### 4.3 Vercel 部署（备选）

仓库内 `frontend/vercel.json` 当前为：

```json
{
  "rewrites": [
    { "source": "/api/(.*)",      "destination": "http://<后端公网地址>/api/$1" },
    { "source": "/uploads/(.*)",  "destination": "http://<后端公网地址>/uploads/$1" }
  ]
}
```

使用 Vercel 时注意：

1. 把 `<后端公网地址>` 换成**稳定**的公网 HTTPS 域名（当前文件中的 cpolar 临时隧道地址会过期，不可用于生产）。
2. 若前端域名与后端域名不同源（例如 Vercel 域名 `xxx.vercel.app` 直连后端），后端必须设置 `CORS_ALLOWED_ORIGINS` 包含该域名；使用上表 rewrites 同源代理时则不需要。
3. Vercel 的 rewrite 只是代理，**后端仍需可从公网访问**；不要依赖会过期的隧道。

### 4.4 静态资源缓存建议

- `dist/assets/*`（带内容哈希）：`Cache-Control: public, max-age=31536000, immutable`
- `index.html`：`Cache-Control: no-cache`
- `knowledge/` 下的 HTML：可按周缓存，或统一 `no-cache` 便于内容更新。

---

## 5. Nginx 完整配置示例

文件：`/etc/nginx/sites-available/mistake-book.conf`（按实际域名与路径修改）

```nginx
# HTTP → HTTPS 跳转
server {
    listen 80;
    server_name ty66666.cloud www.ty66666.cloud;
    return 301 https://$host$request_uri;
}

server {
    listen 443 ssl http2;
    server_name ty66666.cloud www.ty66666.cloud;

    ssl_certificate     /etc/letsencrypt/live/ty66666.cloud/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/ty66666.cloud/privkey.pem;
    ssl_protocols TLSv1.2 TLSv1.3;
    ssl_ciphers HIGH:!aNULL:!MD5;

    # 上传大小：与后端 spring.servlet.multipart 对齐（单文件 10MB / 请求 50MB）
    client_max_body_size 50m;

    # ---------- 前端静态 ----------
    root /var/www/mistake-book;
    index index.html;

    location / {
        try_files $uri $uri/ /index.html;
    }

    location /assets/ {
        expires 1y;
        add_header Cache-Control "public, immutable";
        try_files $uri =404;
    }

    location = /index.html {
        add_header Cache-Control "no-cache";
    }

    # ---------- 后端 API ----------
    location /api/ {
        proxy_pass http://127.0.0.1:9999;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_read_timeout 60s;
    }

    # ---------- 图片（后端本机磁盘，经后端 /uploads 映射） ----------
    location /uploads/ {
        proxy_pass http://127.0.0.1:9999;
        proxy_set_header Host $host;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        expires 1h;
    }

    # 可选：若把上传目录直接挂在 Nginx 上，性能更好（需自行确保与后端同目录）：
    # location /uploads/ {
    #     alias /home/ubuntu/mistake-book/uploads/;
    #     expires 1h;
    # }
}
```

启用：

```bash
sudo ln -sf /etc/nginx/sites-available/mistake-book.conf /etc/nginx/sites-enabled/
sudo nginx -t && sudo systemctl reload nginx
```

> 若 `/api` 与 `/uploads` 由同一域名提供，前端与后端**同源**，无需额外 CORS 配置；`CORS_ALLOWED_ORIGINS` 仍建议保留为 `https://ty66666.cloud` 以防其它入口。

---

## 6. HTTPS 证书

Let's Encrypt（certbot）示例：

```bash
sudo apt install -y certbot python3-certbot-nginx
sudo certbot --nginx -d ty66666.cloud -d www.ty66666.cloud
# 自动续期由 certbot timer 负责，验证：
sudo systemctl status certbot.timer
sudo certbot renew --dry-run
```

- 微信小程序要求请求域名为 **HTTPS + 已备案域名**，不能用 IP 或 HTTP（见 §7）。
- 证书到期前 certbot 自动续期并 reload Nginx；若使用其它证书，请把 §5 的证书路径对上。

---

## 7. 微信小程序发布

1. **配置服务器域名**：登录[微信公众平台](https://mp.weixin.qq.com/) → 开发管理 → 开发设置 → 服务器域名：
   - `request 合法域名`：`https://ty66666.cloud`（与 `miniapp/app.js` 中的 `baseUrl` 一致）
   - `uploadFile 合法域名`：同上
   - `downloadFile 合法域名`：同上（图片预览用）
   - 要求：HTTPS、已 ICP 备案、不带端口、无 IP。
2. **修改 `miniapp/app.js` 的 `baseUrl`**：当前仓库中为开发地址 `http://122.51.45.199:3000`（Vite 开发服，真机无法访问）。上线前改为 `https://ty66666.cloud`。
3. **配置 AppID**：`miniapp/project.config.json` 的 `appid` 当前为 `wx4ca0e36267ddd509`，请确认为你的正式小程序 AppID；`project.private.config.json`（含本机私有设置）已在 `.gitignore` 中，不会入库。
4. **开发者工具**：导入 `miniapp/` 目录 → 检查「详情 → 本地设置」中「不校验合法域名」仅在开发时勾选，真机预览/提交前应关闭 `urlCheck` 并确认域名已配置。
5. **上传与提交审核**：开发者工具「上传」→ 微信公众平台「版本管理」→ 提交审核 → 发布。审核期间确保后端 `https://ty66666.cloud` 可公网访问且证书有效。
6. **登录态**：小程序 Token 存本地存储，后端侧 `token:<userId>` 在 Redis 中 7 天，退出登录会调用 `/api/auth/logout` 使 Token 立即失效。

---

## 8. 上线检查清单

发布前逐项确认（✅ 表示必须满足）：

**安全**
- [ ] ✅ `JWT_SECRET` 为 ≥32 字符随机串，未使用默认值/仓库内历史值
- [ ] ✅ `MYSQL_PASSWORD`、`REDIS_PASSWORD` 为强密码；MySQL/Redis/Mongo 端口**不对公网开放**（安全组/防火墙）
- [ ] ✅ 环境变量文件权限 `600`，不在仓库、不在日志中打印
- [ ] ✅ `DOCS_ENABLED=false`（接口文档已关闭，访问 `/doc.html` 返回 404）
- [ ] ✅ 历史泄露过的旧密钥（MySQL root 密码、Redis 密码、JWT secret）已全部轮换
- [ ] ✅ `CORS_ALLOWED_ORIGINS` 仅包含实际前端域名（同源部署时至少保留自身域名）
- [ ] ✅ `JPA_DDL_AUTO` 稳定后设为 `validate`/`none`
- [ ] ✅ `JPA_SHOW_SQL=false`、`LOG_LEVEL=INFO`

**功能**
- [ ] ✅ 前端可访问，刷新 `/dashboard` 等子路由不 404（`try_files` 生效）
- [ ] ✅ 注册/登录闭环通过（§3.5 第 5 步）
- [ ] ✅ 上传图片后返回的 `/uploads/xxx` 可正常加载（Nginx 反代 `/uploads/` 生效）
- [ ] ✅ 未登录访问 `/api/mistakes` 返回 401
- [ ] ✅ CORS 预检：允许来源返回 `Access-Control-Allow-Origin`，非法来源返回 403
- [ ] ✅ 学习概览统计数字正确（依赖 `/api/mistakes/stats`）

**运维**
- [ ] ✅ systemd 服务开机自启、异常自动重启（`Restart=always`）
- [ ] ✅ 日志可查看：`/var/log/mistake-book.log`、`/var/log/mistake-book.error.log`
- [ ] ✅ 数据库与 `uploads/` 已纳入备份，且**做过一次恢复演练**
- [ ] ✅ 证书自动续期生效（`certbot renew --dry-run`）
- [ ] ✅ 回滚用旧 jar/旧 `dist` 已保留（§11）

**小程序**
- [ ] ✅ `baseUrl` 为 `https://ty66666.cloud`，服务器域名已在公众平台配置
- [ ] ✅ 真机预览验证登录、错题 CRUD、图片上传/预览、状态切换

---

## 9. 同仓库其他服务（简述）

以下子系统与错题本主服务相互独立，部署方式各异，详细步骤见各自目录：

| 目录 | 技术栈 | 端口 | 部署方式 |
|---|---|---|---|
| `agent-service/` | Python FastAPI | 8000 | `deploy-code-assistant.sh` 启动 + Nginx |
| `knowledge-base/` | Python FastAPI + ChromaDB | 8001 | systemd `knowledge-base/knowledge-base.service`，Nginx `/kb-api/` |
| `customer-service/` | Python FastAPI + 前端 | — | 见 `docs/ai-customer-service-*.md` |
| `video-generator/` | Python FastAPI + 前端 | 8430 | systemd `video-generator/deploy/video-generator.service` |
| `code-assistant/` | Vite 前端 | — | `deploy-code-assistant.sh` 构建后复制到 `/var/www/code-assistant/` |

> 注意：这些服务的 `.env`/密钥同样不入库；`deploy-code-assistant.sh` 中使用路径 `/home/ubuntu/workplace/mistake-book/...`，与主服务部署路径保持一致。

---

## 10. 运维与排障

### 10.1 日志

| 日志 | 位置 | 说明 |
|---|---|---|
| 应用日志 | `/var/log/mistake-book.log`（systemd）或 `./logs/mistake-book.log`（默认配置） | Spring Boot 应用日志 |
| 错误日志 | `/var/log/mistake-book.error.log` | systemd 捕获的 stderr |
| Nginx | `/var/log/nginx/access.log`、`error.log` | 反代与静态访问 |
| 数据库 | `/var/log/mysql/error.log` | MySQL |

```bash
journalctl -u mistake-book -n 200 --no-pager
tail -f /var/log/mistake-book.log /var/log/mistake-book.error.log
```

### 10.2 重启 / 停止

```bash
sudo systemctl restart mistake-book
sudo systemctl stop mistake-book
sudo systemctl start mistake-book
```

### 10.3 备份与恢复

**MySQL**

```bash
# 备份（建议 crontab 每日 3:00）
mysqldump -u mistakebook -p'<密码>' --single-transaction --routines --triggers mistakebook \
  | gzip > /backup/mistakebook-$(date +%F).sql.gz

# 恢复
gunzip < /backup/mistakebook-2026-12-19.sql.gz | mysql -u mistakebook -p'<密码>' mistakebook
```

**upload 目录**

```bash
tar czf /backup/uploads-$(date +%F).tar.gz -C /home/ubuntu/mistake-book uploads
# 恢复：tar xzf ... -C /home/ubuntu/mistake-book
```

**Redis**：Token/限流/疑难点均可再生，可不做持久化备份；但如果希望保留知识疑难点，可开启 AOF/RDB。

### 10.4 一键自检脚本（建议每月跑一次）

```bash
BASE=https://ty66666.cloud
echo "api 401  : $(curl -s -o /dev/null -w '%{http_code}' $BASE/api/mistakes)"
echo "docs 404 : $(curl -s -o /dev/null -w '%{http_code}' $BASE/doc.html)"
echo "index 200: $(curl -s -o /dev/null -w '%{http_code}' $BASE/)"
echo "title    : $(curl -s $BASE/ | grep -o '<title>[^<]*' )"
echo "kb静态   : $(curl -s -o /dev/null -w '%{http_code}' $BASE/knowledge/grade1-up/chinese.html)"
```

期望：`api 401`、`docs 404`、`index 200`、`title 错题本 - 学生智能学习助手`。

### 10.5 常见排障

| 现象 | 排查 |
|---|---|
| 启动报 `Port 9999 already in use` | `ss -lntp | grep 9999` 找占用进程，或改 `SERVER_PORT` |
| 启动报 Hikari `Connection is not available ... 30s` | MySQL 地址/端口/密码/安全组；首次冷启动连接池超时属正常，重试即好（若持续则查 `MYSQL_*`） |
| `Access denied for user` | `MYSQL_USERNAME/MYSQL_PASSWORD` 与 MySQL 用户不一致 |
| 登录返回 500 | 多为 Redis 不可达；查 `REDIS_HOST/PORT/PASSWORD` 与 Redis 日志 |
| 图片上传 400「仅支持 JPG/PNG/GIF/WEBP」 | 文件头校验未通过（改扩展名/伪造文件会被拒），属于预期 |
| 图片在页面上 404 | Nginx 未配 `/uploads/` 反代，或 `UPLOAD_DIR` 与 Nginx 配置路径不一致 |
| 刷新子路由 404 | Nginx 缺少 `try_files $uri $uri/ /index.html;` |
| 浏览器报 CORS 错误 | `CORS_ALLOWED_ORIGINS` 未包含前端来源；同源部署可避免 |
| 登录被锁 429「密码错误次数过多」 | 触发登录限流（5 次/10 分钟）；等待 10 分钟或删除 Redis `login:fail:<username>` |
| `/doc.html` 返回 404 | 预期行为（`DOCS_ENABLED=false`）；临时测试可设 `DOCS_ENABLED=true` 重启 |
| 修改了 `application-local.yml` 不生效 | 该文件仅在 `local` profile 且位于 `backend/config/` 时读取；生产用环境变量 |
| 启动时 Mongo 连接告警 | 未部署 Mongo 属正常，不影响启动；可忽略或按 §2.2 排除自动配置 |

---

## 11. 回滚方案

发布前保留以下三样即可随时回滚：

```bash
# 1) 旧后端 jar
cp backend/target/mistake-book-1.0.0.jar /backup/mistake-book-1.0.0.jar.$(date +%Y%m%d%H%M)
# 2) 旧前端 dist
tar czf /backup/frontend-dist-$(date +%Y%m%d%H%M).tar.gz -C frontend dist
# 3) 发布前数据库快照
mysqldump ... | gzip > /backup/mistakebook-pre-release.sql.gz
```

回滚步骤：

```bash
sudo systemctl stop mistake-book
cp /backup/mistake-book-1.0.0.jar.<时间戳> backend/target/mistake-book-1.0.0.jar
sudo systemctl start mistake-book
# 前端
sudo rsync -a --delete /backup/frontend-dist-<时间戳>/ /var/www/mistake-book/
# 如涉及表结构变更导致不兼容，按需恢复数据库快照
gunzip < /backup/mistakebook-pre-release.sql.gz | mysql -u mistakebook -p'<密码>' mistakebook
```

> 回滚数据库会丢失发布后新写入的数据，仅在结构不兼容时使用。

---

## 12. 常见问题 FAQ

**Q1：本地开发怎么启动？**
```bash
# 后端：复制模板并按需填本地库密码（已 gitignore）
cp backend/src/main/resources/application-local.yml.example backend/config/application-local.yml
cd backend && mvn spring-boot:run            # 默认 profile=local，读取 backend/config/application-local.yml

# 前端
cd frontend && npm install && npm run dev     # http://localhost:3000，/api 代理到 127.0.0.1:9999
```

**Q2：生产能不能继续用 `application.yml` 里写死的连接串？**
不能。仓库及 git 历史中曾出现过的明文密钥必须视为已泄露：先轮换 MySQL/Redis 密码和 JWT secret，再只通过环境变量下发。

**Q3：为什么 `SPRING_PROFILES_ACTIVE` 默认是 `local`？**
为本地开发零配置；生产环境不创建 `backend/config/application-local.yml` 时它等价于「无额外配置」，此时环境变量就是全部配置来源。仍建议显式设置 `SPRING_PROFILES_ACTIVE=prod` 以表明意图。

**Q4：升级后旧用户的登录态会失效吗？**
同一次部署未更改 `JWT_SECRET` 不会；若轮换了 `JWT_SECRET`，所有 Token 立即失效，用户需要重新登录。**Token 有效还依赖 Redis**：Redis 数据丢失也会导致全部登录态失效。

**Q5：如何临时打开接口文档？**
设置 `DOCS_ENABLED=true` 并重启后端；验证 `https://<域名>/doc.html` 可打开（接口本身仍需登录，文档页可访问）。**用完请改回 `false`**。

**Q6：上传的图片怎么从旧服务器迁移到新服务器？**
同时迁移 `MYSQL` 数据与 `UPLOAD_DIR` 目录（图片 URL 是 `/uploads/<文件名>`，数据库里只存相对路径），两者缺一不可。

**Q7：服务器上需要装 MongoDB 吗？**
当前业务不需要（仅遗留 StudyLog 代码引用），可不部署；启动告警不影响运行。

---

*文档生成日期：2026-12-19。与代码不一致时以代码（`application.yml` 与各端配置）为准，并在本文档同步更新。*
