# Архітектурний план Spring Box (Microservices & Spec-Driven Development)

**Архітектура:** Мікросервісна архітектура (монорепозиторій) з єдиною точкою входу через **API Gateway** та принципом **Database-per-Service**.

**Структура монорепозиторію:**
- `services/api-gateway/` — **API Gateway** (маршрутизація, перевірка JWT, Redis rate limiting, CORS)
- `services/auth-service/` — **Auth & RBAC Service** (AWS Cognito, користувачі, ролі, власна БД `auth_db`)
- `services/catalog-service/` — **Catalog Service** *(Етап 2–3: товари, категорії, S3, Redis, PostgreSQL FTS + Keyset Pagination, SOLID SRP)*
- `services/order-service/` — **Order Service** *(Етап 4: кошик у Redis, замовлення `order_db`, `Idempotency-Key`, атомарне резервування залишків)*
- `services/interaction-service/` — **Interaction & Analytics Service** *(Етап 5: лайки, перегляди, коментарі, Apache Kafka, Cassandra)*
- `frontend/` — **Frontend** (Next.js 15 + React 19 + TypeScript + Tailwind CSS + TanStack Query, спілкується лише з API Gateway)
- `specs/` — Специфікації кожного етапу (API, схеми БД, паттерни, критерії приймання)
- `learn.md` — Журнал навчання (технології, паттерни, кроки по кожній спеці)

**Ролі (RBAC):** `BUYER`, `SELLER`, `ADMIN`

---

## Етап 1: Мікросервісний фундамент — API Gateway, Auth Service, RBAC та Next.js
- **Статус:** Released (`specs/stage-1-auth-rbac.md`)
- **Сервіси:** `api-gateway` + `auth-service` + `frontend`
- **Функціонал:** Реєстрація/логін через AWS Cognito (`HttpOnly` cookies), JWT-валідація на Gateway, RBAC (`BUYER`, `SELLER`, `ADMIN`) та управління ролями в `auth-service`, каркас `frontend/` на Next.js 15.
- **Паттерни та технології:** Microservices, API Gateway (Spring Cloud Gateway), Database-per-Service (PostgreSQL `auth_db` + Flyway), Spring Security, Docker Compose.

## Етап 2: Catalog Service, медіа та Handling Large Blobs (AWS S3)
- **Статус:** Released (`specs/stage-2-catalog-s3.md`)
- **Сервіс:** `catalog-service` (власна БД `catalog_db`)
- **Функціонал:** Сегменти, категорії, CRUD товарів у панелі продавця, завантаження фото та відео товарів.
- **Паттерни та AWS:** **Handling Large Blobs** — Pre-signed URLs для прямого завантаження фото/відео з Next.js в **AWS S3**.

## Етап 3: Пошук, Scaling Reads та Керування категоріями (PostgreSQL FTS + Redis)
- **Статус:** Released (`specs/stage-3-search-scaling-reads.md`, `specs/discussions/catalog-categories-management.md`)
- **Сервіс:** `catalog-service` + `api-gateway` + `frontend`
- **Функціонал:** Повнотекстовий та нечіткий пошук по каталогу, фільтри за категоріями/ціною/наявністю, сортування, Keyset/Cursor-пагінація, кураторський каталог топ-25 категорій із заявками `PENDING` від продавців і модерацією в `/admin`.
- **Паттерни та технології:** **Scaling Reads** — **Redis** (cache-aside для сегментів і товарів, rate limiting), **PostgreSQL Full-Text Search** (`tsvector`, `GIN`, `pg_trgm` `word_similarity`), TanStack Query `staleTime` + `useInfiniteQuery`.

## Етап 4: Order Service — кошик у Redis, Checkout та Керування залишками
- **Статус:** Released (`specs/stage-4-cart-orders.md`)
- **Сервіс:** `order-service` (власна БД `order_db`) + `catalog-service` + `api-gateway` + `frontend`
- **Функціонал:** Кошик у Redis (`cart:{userSub}`), ідемпотентне оформлення замовлення (`Idempotency-Key`), атомарне списання та повернення залишків, історія замовлень покупця (`/orders`), обробка замовлень продавцем (`/seller`), SOLID-рефакторинг сервісів та UI-компонентів.
- **Паттерни та технології:** **Dealing with Contention** (атомарне SQL-оновлення `stock_quantity >= qty` у `catalog-service` → `409 Conflict` при нестачі), **Idempotency-Key**, Database-per-Service (`order_db` + Flyway).

## Етап 5: Event-Driven Architecture, Interaction Service та Observability (Kafka + Cassandra + Grafana)
- **Статус:** Released (`specs/stage-5-kafka-interaction-observability.md`)
- **Сервіси:** `interaction-service` + події з `order-service` / `catalog-service`
- **Функціонал:** Лайки, лічильники переглядів, коментарі та відгуки покупців; асинхронні події замовлень (`OrderCreated`, `OrderCancelled`); збір метрик, логів та аналітики в реальному часі.
- **Паттерни та технології:** **Scaling Writes & Event-Driven Architecture** — **Apache Kafka** (`spring-kafka`, Transactional Outbox, Dead-Letter Queue), **Apache Cassandra** (високонавантажені події активності), **Prometheus + Loki + Grafana** (метрики, централізовані логи, дашборди й алерти).

## Етап 6: Внутрішні платежі, Multi-Step Processes (Temporal) та Real-Time Updates (SSE / WebSockets)
- **Статус:** Released (`specs/stage-6-payments-temporal-realtime.md`)
- **Сервіси:** `payment-service` (`payment_db`) + `order-service` + `api-gateway` + `frontend`
- **Функціонал:** Внутрішня система заявок на оплату (без зовнішнього Stripe API), оркестрація Saga-процесу (резерв → очікування оплати → підтвердження/компенсація), миттєві оновлення статусів замовлень у реальному часі.
- **Паттерни та технології:** **Multi-Step Processes** (**Temporal** Saga), **Real-Time Updates** (SSE / WebSockets поверх Kafka).

## Етап 7: Продакшн-деплой на AWS та CI/CD
- **Статус:** Released (`specs/stage-7-aws-production-deploy.md` — Dockerfiles, GitHub Actions `dev`/`stage`/`prod`, Terraform AWS IaC з безкоштовним `*.cloudfront.net` HTTPS, `COOKIE_SECURE` та CORS)
- **Функціонал:** Повний деплой мікросервісів і фронтенду у продакшн.
- **AWS-інфраструктура:** AWS API Gateway / ALB + ECS/EKS, RDS (PostgreSQL), ElastiCache (Redis), S3 + CloudFront, MSK (Kafka), HTTPS та CI/CD.

## Етап 8: OpenTelemetry, Структуроване Логування та Grafana Телеметрія
- **Статус:** Released (`specs/stage-8-opentelemetry-logging-grafana.md`)
- **Сервіси:** Усі 6 Java-сервісів (`api-gateway`, `auth-service`, `catalog-service`, `order-service`, `interaction-service`, `payment-service`) + `compose.yaml` + `infra/grafana/`
- **Функціонал:** Наскрізний розподілений трейсинг запитів (HTTP, Feign, Kafka), централізоване структуроване логування з `traceId`/`spanId`, кореляція Logs ↔ Traces ↔ Metrics та готові дашборди в Grafana для діагностики збоїв і затримок.
- **Паттерни та технології:** **Distributed Tracing (OpenTelemetry + Micrometer Tracing + Grafana Tempo)**, **Structured Logging (Loki)**, **Prometheus + Grafana Dashboards**.

## Етап 9: Повне тестування перед білдом, E2E на кожну сторінку та Git Hooks
- **Статус:** Released (`specs/stage-9-testing-e2e-hooks.md`)
- **Модулі:** `services/*`, `frontend/e2e/`, `.github/workflows/`, `.githooks/`
- **Функціонал:** Обов'язковий прогін усіх тестів перед кожним білдом/деплоєм у GitHub Actions, Playwright E2E тести для всіх 13 сторінок фронтенду та локальні git-хуки `pre-commit` / `pre-push`.
