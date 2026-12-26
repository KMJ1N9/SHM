<p align="center">
  <h1 align="center">校园二手交易平台 <br><sub>Campus C2C Marketplace</sub></h1>
  <p align="center">
    <img src="https://img.shields.io/badge/Spring%20Boot-3.2.7-brightgreen" alt="Spring Boot">
    <img src="https://img.shields.io/badge/Spring%20Cloud-2023.0.5-blue" alt="Spring Cloud">
    <img src="https://img.shields.io/badge/uni--app-Vue%203-4FC08D" alt="uni-app">
    <img src="https://img.shields.io/badge/Docker-Compose-2496ED" alt="Docker">
    <img src="https://img.shields.io/badge/tests-566%2B%20passed-success" alt="Tests">
    <img src="https://img.shields.io/badge/license-MIT-yellow" alt="License">
  </p>
</p>

---

> A full-stack C2C second-hand trading platform built for Guangzhou College of Applied Sciences and Technology, featuring a **Spring Cloud microservices backend** and a **uni-app WeChat mini-program frontend**.

> 广州应用科技学院肇庆校区 C2C 二手交易微信小程序，后端采用 **Spring Cloud 微服务分布式架构**，前端基于 **uni-app (Vue 3)**。

---

## Screenshots / 功能截图

> *Replace the placeholders below with actual screenshots.*

<p align="center">
  <table>
    <tr>
      <td align="center"><b>首页 Home</b></td>
      <td align="center"><b>商品详情 Product</b></td>
      <td align="center"><b>订单详情 Order</b></td>
      <td align="center"><b>聊天 Chat</b></td>
    </tr>
    <tr>
      <td><img src="docs/screenshots/home.png" width="180"></td>
      <td><img src="docs/screenshots/product.png" width="180"></td>
      <td><img src="docs/screenshots/order.png" width="180"></td>
      <td><img src="docs/screenshots/chat.png" width="180"></td>
    </tr>
  </table>
</p>

---

## Features / 功能模块

### User Side / 用户端 (25 pages / 页面)

| Module 模块 | Description | Highlights |
|-------------|-------------|------------|
| **Home / 首页** | Product feed, search, category & price filters | Dual-column waterfall layout, cursor pagination |
| **Product / 商品** | Publish (3-step wizard), edit, detail, my listings | Image upload via COS STS, sensitive word filter |
| **Order / 订单** | Order list (buyer/seller views), detail with timeline | Bidirectional meet-up confirmation state machine |
| **Chat / 聊天** | Real-time buyer-seller messaging | Tencent Cloud IM SDK |
| **Review / 评价** | Mutual rating after order completion | Star rating + text, credit score system |
| **Report / 举报** | Report submission with evidence images | Admin ticket processing workflow |
| **User / 用户** | Profile, credit score, settings, my reviews | Role-based access control |

### Admin Side / 管理后台 (6 modules)

| Module | Description |
|--------|-------------|
| Dashboard | User / product / order / report statistics |
| User Management | Ban / unban, role assignment |
| Product Management | Take down违规 listings |
| Ticket Processing | Report review & resolution |
| Audit Log | Admin operation history |
| Sensitive Words | DFA-based word library management |

---

## Tech Stack / 技术栈

### Java Backend / Java 分布式后端 (Primary)

| Category | Technology | Version | Purpose |
|----------|-----------|---------|---------|
| Framework | Spring Boot + Spring Cloud + Spring Cloud Alibaba | 3.2.7 / 2023.0.5 / 2023.0.1.0 | Microservices foundation |
| Gateway | Spring Cloud Gateway | 4.1.6 | Unified entry: routing + JWT auth |
| Service Discovery | Nacos | 2.5.2 | Registration, discovery & config center |
| RPC | OpenFeign + LoadBalancer | 4.1.4 | Declarative inter-service calls |
| Flow Control | Sentinel | 1.8.6 | Multi-dimensional rate limiting & circuit breaking |
| Distributed Tx | Seata (AT Mode) | 2.0.0 | Cross-service data consistency |
| Messaging | RocketMQ | 2.3.0 | Async event-driven notifications |
| Distributed Lock | Redisson (WatchDog) | 3.25.2 | Order concurrency safety |
| Cache | Redis + Lettuce | 7.x | Cache-Aside + Token blacklist |
| Database | MySQL + MyBatis + Flyway | 8.0 | Native SQL + versioned migration |
| Auth | Spring Security + jjwt (Dual Token) | 0.12.6 | Stateless JWT + refresh flow |
| Tracing | Micrometer Tracing + Brave + Zipkin | 1.2.5 | Full-link distributed tracing |
| Monitoring | Prometheus + Grafana + Actuator | latest | JVM/DB/Redis/Disk dashboard |
| Testing | JUnit 5 + Mockito | — | Unit + integration tests |
| Deployment | Docker Compose | — | 10 containers, one command |

### Node.js Backend / Node.js 后端 (Alternative)

> A secondary Express 5-layer backend sharing the same API contract — switch with a single config line.

Express 5-Layer Architecture + mysql2 (no ORM) + JWT Dual Token + Winston logger + Vitest (207 tests)

### Frontend / 前端

uni-app (Vue 3 Composition API) + Pinia + SCSS Design Tokens → WeChat Mini Program / 微信小程序

### Infrastructure / 基础设施

| Service | Port | Purpose |
|---------|------|---------|
| Gateway | `:8080` | Unified API entry |
| Core Service | `:8081` | Products / Orders / Users / Reviews / Reports |
| Admin Service | `:8082` | Admin dashboard / Audit / Sensitive words |
| IM Connector | `:8083` | Tencent IM UserSig + COS STS credentials |
| Nacos | `:8848` | Service discovery & config |
| MySQL | `:3306` | Primary database |
| Redis | `:6379` | Cache & distributed lock |
| Zipkin | `:9411` | Distributed tracing |
| Prometheus | `:9090` | Metrics collection |
| Grafana | `:3001` | Monitoring dashboard |

---

## Architecture / 架构

```
                ┌─────────────────────────────────┐
                │   uni-app (Vue 3) 微信小程序      │
                └──────────────┬──────────────────┘
                               │ HTTPS
                ┌──────────────┴──────────────────┐
                │    Gateway (:8080)               │
                │    JWT Auth + Route + CORS        │
                └──────────────┬──────────────────┘
                               │
        ┌──────────────────────┼──────────────────────┐
        │                      │                      │
        ▼                      ▼                      ▼
  ┌───────────┐        ┌───────────┐        ┌────────────┐
  │ Core      │        │ Admin     │        │IM Connector│
  │ :8081     │◄──────►│ :8082     │        │ :8083      │
  │ Products  │ Feign  │ Dashboard │        │ UserSig    │
  │ Orders    │        │ Audit Log │        │ COS STS    │
  │ Users     │        │ Sensitive │        │            │
  │ Reviews   │        │ Tickets   │        │            │
  └─────┬─────┘        └─────┬─────┘        └──────┬─────┘
        │                    │                      │
        └────────────────────┼──────────────────────┘
                             │
        ┌────────────────────┼──────────────────────┐
        │                    │                      │
        ▼                    ▼                      ▼
  ┌───────────┐      ┌───────────┐         ┌───────────┐
  │ MySQL :3306│     │ Redis :6379│        │Nacos :8848│
  │  Primary DB│     │Cache + Lock│        │Discovery  │
  └───────────┘      └───────────┘         │Config     │
                                            └───────────┘
        ┌──────────────────────────────────────┐
        │  Sentinel · Seata · RocketMQ         │
        │  Zipkin · Prometheus · Grafana       │
        └──────────────────────────────────────┘
```

---

## Core Business Flow / 核心业务流程

### Order State Machine / 订单状态机

```
                     ┌── buyer/seller cancels ──► [cancelled]
                     │
  [pending] ────────► [met_pending] ──────────► [met] ──► [completed]
       │                  │                         │
       │    Party A       │ Party A cancels          │ buyer confirms
       │    initiates     │ (reverts to pending)     │ receipt
       │    meet-up       │                         │
       │                  │ Party B confirms        │
       │   (both initiate │ meet-up                 │
       │    simultaneously │                        │
       │    → auto met)    │                        │
       │                  │                         │
       └──────────────────┴─────────────────────────┘
```

**Bidirectional Meet-up Confirmation / 面交双向确认：**
- Either party initiates → status becomes `met_pending`
- The other party must confirm → status becomes `met`
- If both parties initiate simultaneously → auto-confirmed
- Initiator can cancel their request → reverts to `pending`
- Solves the trust problem in C2C face-to-face transactions

### Authentication Flow / 认证流程

```
WeChat getPhoneNumber → Server decrypts phone →
  New user? → Auto-register (nickname: "微信用户", credit: 100)
  Existing user? → Check ban status →
  JWT Dual Token (Access 15min + Refresh 7day) →
  Frontend interceptor manages silent refresh via refreshQueue
```

---

## API Overview / API 总览

> 43 endpoints across 9 resource groups. Full documentation via Swagger UI at `/swagger-ui.html`.

| Group | Endpoints | Auth Required | Description |
|-------|:---------:|:------------:|-------------|
| **Auth** | `POST /login` `POST /refresh` `GET /me` | Login exempt | JWT authentication |
| **Products** | `GET/POST /products` `GET/PUT/DELETE /products/:id` `GET /products/my` | Mixed | CRUD + search + filter |
| **Orders** | `POST /orders` `GET /orders` `GET/PUT /orders/:id` `PUT /orders/:id/met/*` | Required | Full lifecycle + meet-up confirmation |
| **Upload** | `GET /upload/cos-credential` `POST /upload/image` | Required | COS STS + local fallback |
| **Reviews** | `POST /reviews` `GET /reviews/order/:id` | Required | Mutual rating system |
| **Reports** | `POST /reports` `GET /reports` `GET /reports/:id` | Required | Report submission & tracking |
| **IM** | `POST /im/usersig` | Required | Tencent IM UserSig |
| **Admin** | `GET /admin/*` `PUT /admin/*` | Admin only | Dashboard + user/product/ticket management |
| **Health** | `GET /api/health` | Public | Aggregated health check |

**Response Format / 响应格式：**
```json
{ "code": 0, "message": "success", "data": {} }
```
All APIs return HTTP 200. Errors are distinguished by `code` (30 error codes).

---

## Database / 数据库

### Entity Relationship / ER 图

```
  users ──┬── products (seller_id)
          ├── orders (buyer_id)
          ├── orders (seller_id)
          ├── reviews (reviewer_id)
          ├── reviews (reviewee_id)
          ├── reports (reporter_id)
          └── reports (reported_user_id)

  products ──┬── orders (product_id)
             └── reports (product_id)

  orders ──┬── reviews (order_id)
           └── reports (order_id)
```

### Tables / 表 (14 tables)

| # | Table | Purpose |
|:--|-------|---------|
| 1 | `users` | User accounts & profiles |
| 2 | `products` | Product listings |
| 3 | `orders` | Order transactions |
| 4 | `reviews` | Mutual ratings |
| 5 | `reports` | User reports |
| 6 | `categories` | Product categories |
| 7 | `notifications` | System notifications |
| 8 | `chat_sessions` | IM session records |
| 9 | `admin_logs` | Admin operation audit |
| 10 | `sensitive_words` | DFA filter word bank |
| 11 | `credit_records` | Credit score history |
| 12 | `idempotent_keys` | Duplicate request prevention |
| 13 | `banners` | Homepage banners |
| 14 | `feedbacks` | User feedback |

---

## Quick Start / 快速启动

### Prerequisites / 前置条件

- JDK 17+ & Maven 3.8+
- Docker Desktop
- Local MySQL running on port 3306
- `.env` configured (copy `.env.example` → `.env`)

### One Command / 一键启动

```bash
# 1. Build JARs
cd server-java
mvn -pl common install -DskipTests
mvn -pl gateway,core-service,admin-service,im-connector clean package spring-boot:repackage -DskipTests

# 2. Launch all services
docker compose up -d

# 3. Start frontend
cd ../miniprogram
npm install
npm run dev:mp-weixin
```

### Access / 访问地址

| Service | URL |
|---------|-----|
| API Gateway | http://localhost:8080 |
| Health Check | http://localhost:8080/api/health |
| Swagger UI | http://localhost:8080/swagger-ui.html |
| Grafana | http://localhost:3001 (admin / admin) |
| Prometheus | http://localhost:9090 |
| Zipkin | http://localhost:9411 |

### Re-deploy After Code Changes / 改代码后重新部署

```bash
# If you modified common module:
mvn -pl common install -DskipTests
mvn -pl gateway,core-service,admin-service,im-connector clean package spring-boot:repackage -DskipTests

# If you only modified a single service:
mvn -pl core-service clean package spring-boot:repackage -DskipTests

# Rebuild & restart
docker compose down
docker compose build --no-cache core-service
docker compose up -d
```

---

## Testing / 测试

```bash
# Java backend (~330 cases)
cd server-java && mvn test

# Node.js backend (207 cases)
cd server && npx vitest run

# Python API smoke test (14 core endpoints)
python test-api.py          # Java backend
python test-api.py node     # Node.js backend
python test-api.py --all    # Both + contract comparison
```

---

## Technical Decisions / 技术决策

| Decision | Choice | Rationale |
|----------|--------|-----------|
| ORM | MyBatis + Mapper XML | Transparent SQL, same style as Node.js raw SQL layer |
| DB Migration | Flyway | `CREATE TABLE IF NOT EXISTS` idempotent, 5 version history |
| Auth | JWT Dual Token | Balance between security (short Access) and UX (long Refresh) |
| Distributed Lock | Redisson RLock | WatchDog auto-renewal avoids lock timeout issues |
| Distributed Tx | Seata AT Mode | Minimal code intrusion — just `@GlobalTransactional` |
| Frontend Framework | uni-app (Vue 3) | Single codebase → WeChat Mini Program, future multi-platform |
| Image Upload | COS STS direct upload | Zero server bandwidth, temporary key expires in 30 min |
| API Error Model | HTTP 200 + body.code | Frontend interceptor uses `body.code` only; avoids 4xx console noise |

---

## Project Structure / 项目结构

```
campus-market/
├── miniprogram/              uni-app frontend (25 pages)
│   ├── src/
│   │   ├── pages/            25 pages organized by module
│   │   ├── components/       7 reusable components
│   │   ├── api/              6 API modules
│   │   ├── store/            3 Pinia stores
│   │   └── styles/           SCSS design tokens
│   └── manifest.json
├── server/                   Node.js Express backend (alternative)
│   └── src/
│       ├── routes/           10 route modules
│       ├── controllers/      10 controllers
│       ├── services/         12 services
│       ├── repository/       6 data access layers
│       └── models/           mysql2 connection pool
├── server-java/              Java distributed backend (primary)
│   ├── common/               Shared library (entities, DTOs, enums, utils)
│   ├── gateway/              API Gateway (:8080)
│   ├── core-service/         Core business (:8081)
│   ├── admin-service/        Admin management (:8082)
│   ├── im-connector/         IM & COS integration (:8083)
│   ├── docker-compose.yml    Docker orchestration (10 containers)
│   └── Dockerfile
├── docs/                     Project documentation (24+ docs)
├── rules/                    14 coding standards
├── test-api.py               Python API automation test
└── .github/workflows/        CI/CD pipelines
```

---

## Documentation / 文档

- [技术架构文档](docs/技术架构文档.md) — Architecture design & DDL
- [API 接口文档](docs/API接口文档.md) — 43 endpoint specifications
- [数据库 ER 图](docs/数据库ER图.md) — 14 tables, 19 relationships, 28 indexes
- [UI 设计系统文档](docs/UI设计系统文档.md) — Design tokens & component specs
- [前端架构文档](docs/前端架构文档.md) — Page tree & component dependency
- [PRD](docs/PRD-校园二手交易小程序.md) — Product requirements
- [测试计划](docs/测试计划.md) — 134 test cases
- [运维手册](docs/运维手册.md) — Deployment, backup, monitoring

---

## License / 许可证

MIT — Personal learning & campus service project / 个人学习与校园服务项目。
