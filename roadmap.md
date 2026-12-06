# Архітектурний план Spring Box (Microservices & Spec-Driven Development)

**Архітектура:** Мікросервісна архітектура (монорепозиторій) з єдиною точкою входу через **API Gateway** та принципом **Database-per-Service**.

**Структура монорепозиторію:**
- `services/api-gateway/` — **API Gateway** (маршрутизація, перевірка JWT, rate limiting, CORS)
- `services/auth-service/` — **Auth & RBAC Service** (AWS Cognito, користувачі, ролі, власна БД `auth_db`)
- `services/catalog-service/` — **Catalog Service** *(Етап 2–3: товари, категорії, S3, Redis, PostgreSQL FTS)*
- `services/interaction-service/` — **Interaction Service** *(Етап 4: лайки, перегляди, коментарі, Kafka, Cassandra)*
- `services/order-service/` — **Order & Payment Service** *(Етап 5–6: кошик, замовлення, Temporal Saga, оплата, Flink)*
- `frontend/` — **Frontend** (React SPA, спілкується лише з API Gateway)
- `specs/` — Специфікації кожного етапу (API, схеми БД, паттерни, критерії приймання)
- `learn.md` — Журнал навчання (технології, паттерни, кроки по кожній спеці)

**Ролі (RBAC):** `BUYER`, `SELLER`, `ADMIN`

---

## Етап 1: Мікросервісний фундамент — API Gateway, Auth Service, RBAC та React
- **Статус:** Released (`specs/stage-1-auth-rbac.md`)
- **Сервіси:** `api-gateway` + `auth-service` + `frontend`
- **Функціонал:** Реєстрація/логін через AWS Cognito, JWT-валідація на Gateway, RBAC (`BUYER`, `SELLER`, `ADMIN`) та управління ролями в `auth-service`, каркас `frontend/` на React.
- **Паттерни та технології:** Microservices, API Gateway (Spring Cloud Gateway), Database-per-Service (PostgreSQL `auth_db` + Flyway), Spring Security, Docker Compose.

## Етап 2: Catalog Service, медіа та Handling Large Blobs (AWS S3)
- **Статус:** Released (`specs/stage-2-catalog-s3.md`)
- **Сервіс:** `catalog-service` (власна БД `catalog_db`)
- **Функціонал:** Сегменти, категорії, CRUD товарів у панелі продавця, завантаження фото та відео товарів.
- **Паттерни та AWS:** **Handling Large Blobs** — Pre-signed URLs для прямого завантаження фото/відео з React в **AWS S3**, роздача через CloudFront CDN.

## Етап 3: Пошук та Scaling Reads (PostgreSQL FTS + Redis)
- **Статус:** Pending Release (`specs/stage-3-search-scaling-reads.md`)
- **Сервіс:** `catalog-service` + `api-gateway`
- **Функціонал:** Швидкий повнотекстовий пошук по великому каталогу, фільтри за категоріями/ціною/наявністю, сортування.
- **Паттерни та технології:** **Scaling Reads** — **Redis** (cache-aside для карток товарів і категорій, rate limiting), **PostgreSQL Full-Text Search** (`tsvector`, `GIN`, `pg_trgm` для пошуку з одруківками).

## Етап 4: Interaction Service — лайки, коментарі та Scaling Writes (Kafka + Cassandra)
- **Сервіс:** `interaction-service`
- **Функціонал:** Лайки, лічильники переглядів, коментарі та відгуки покупців.
- **Паттерни та технології:** **Scaling Writes** — події лайків/переглядів летять у **Kafka** (з Zookeeper/KRaft), запис високонавантажених подій/активності в **Apache Cassandra**, **Dead-Letter Queue (DLQ)** для обробки збоїв.

## Етап 5: Order Service — замовлення, платежі, Multi-Step Processes (Temporal)
- **Сервіс:** `order-service` + `payment-service`
- **Функціонал:** Кошик, оформлення замовлення, резервування товару, інтеграція платіжної системи, статуси доставки.
- **Паттерни та технології:** **Multi-Step Processes & Managing Long-Running Tasks** — оркестрація Saga-процесу (резерв → оплата → підтвердження/компенсація) через **Temporal**, **Dealing with Contention** (оптимістичне блокування / Redis-локи при купівлі останніх одиниць товару).

## Етап 6: Real-Time Updates та Stream Processing (Flink + WebSockets)
- **Сервіс:** `analytics-service` / `notification-service`
- **Функціонал:** Миттєві оновлення статусів замовлень, залишків товарів у реальному часі, жива аналітика продажів для продавця.
- **Паттерни та технології:** **Real-Time Updates** (WebSockets / SSE), **Apache Flink** (потокова агрегація подій з Kafka у реальному часі).

## Етап 7: Продакшн-деплой на AWS
- **Функціонал:** Повний деплой мікросервісів і фронтенду у продакшн.
- **AWS-інфраструктура:** AWS API Gateway / ALB + ECS/EKS, RDS (PostgreSQL), ElastiCache (Redis), S3 + CloudFront, MSK/Kafka, HTTPS та CI/CD.
