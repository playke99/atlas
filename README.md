# 实训室管理系统

面向高校的实训室/实验室综合管理系统：场地预约、物料与固定资产、申领归还、组织与权限、操作审计。

> 服务福州软件职业技术学院真实业务场景，非比赛/演示作品。

## 技术栈

| 层 | 选型 |
| --- | --- |
| 后端框架 | Spring Boot 4.1.1 |
| 语言 / 运行时 | Java 17 LTS（Eclipse Temurin 17.0.20+） |
| ORM | MyBatis-Plus 3.5.17（Boot 4 starter） |
| 认证 | JWT（jjwt 0.12.6，HS256 无状态）+ RBAC |
| 数据库 | MySQL 8.x（`DATETIME(3)` 存 UTC） |
| 接口文档 | Knife4j 4.5.0 + springdoc 3.1.1 |
| 构建 | Maven 3.10 / Maven Wrapper 3.3.4 |
| 前端 | Vue 3.5 + Vite 8 + Element Plus 2.14 + Pinia 4 |
| 前端工具链 | Node.js 24.21 LTS / npm 12.2、Vitest 5、ESLint 10 |

## 仓库结构

```
.
├── pom.xml              # 后端 Maven 工程（仓库根目录）
├── src/main/java        # 后端源码（com.labmanage）
├── src/test             # 后端测试（H2 内存库 + 真实 HTTP）
├── frontend/            # 前端独立工程（Vue 3 + Vite）
├── sql/                 # 数据库脚本（基线 + migrations）
└── docs/                # 产品、设计、规范文档
```

## 快速启动

### 1. 数据库初始化

```powershell
# 创建数据库（dev / test 二选一或两个都建）
mysql -u root -p -e "CREATE DATABASE IF NOT EXISTS new_system CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;"
mysql -u root -p -e "CREATE DATABASE IF NOT EXISTS new_system_test CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;"

# 导入基线（45 表 + 种子数据）
$OutputEncoding = [System.Text.UTF8Encoding]::new($false)
Get-Content -Raw -Encoding UTF8 .\sql\new_system_baseline.sql | mysql -u root -p new_system
Get-Content -Raw -Encoding UTF8 .\sql\new_system_baseline.sql | mysql -u root -p new_system_test
```

详见 [sql/README.md](sql/README.md)。

### 2. 环境变量配置

复制 `.env.example` 为 `.env` 并填入真实值（`.env` 已在 `.gitignore` 中排除）：

```powershell
cp .env.example .env
# 编辑 .env 填入数据库密码、JWT 密钥等
```

或直接在当前会话注入：

```powershell
$env:DB_USERNAME = 'root'
$env:DB_PASSWORD = '<你的密码>'
$env:JWT_SECRET = '<至少32字节的强随机密钥>'
$env:SERVER_PORT = '8082'
```

### 3. 后端启动

```powershell
.\mvnw.cmd spring-boot:run
```

生产环境使用 `prod` profile（强制从环境变量读取，无默认值，关闭 API 文档）：

```powershell
$env:SPRING_PROFILES_ACTIVE = 'prod'
.\mvnw.cmd spring-boot:run
```

- 后端接口前缀：`http://localhost:8082/api/v1`
- Knife4j 文档：`http://localhost:8082/doc.html`（prod profile 下自动关闭）

### 4. 前端启动

```powershell
cd frontend
npm ci
npm run dev
```

- 前端地址：`http://localhost:5175`

### 5. 开发账号

预置账号（密码统一 `Admin123456`，生产部署前必须替换）：

| 账号 | 角色 |
| --- | --- |
| `admin` | 实验室管理员 |
| `opsadmin` | 运维管理员 |
| `T20240101` | 教师 |
| `S20240101` | 学生 |

## 验证

```powershell
# 后端
.\mvnw.cmd verify

# 前端
cd frontend
npm run lint
npm run test
npm run build
```

## 文档导航

- 开发约定：[AGENTS.md](AGENTS.md) / [docs/development.md](docs/development.md)
- 数据库设计：[docs/数据库设计.md](docs/数据库设计.md)
- PRD：[docs/智联教室PRD.md](docs/智联教室PRD.md)
- 当前进度：[CURRENT.md](CURRENT.md) / [REQ.md](REQ.md)

## 仓库迁移说明

本仓库自 `xin-L-zhou/-` 完整迁移而来，保留全部 git 历史。
