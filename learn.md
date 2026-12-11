# Журнал навчання — Spring Box

Цей файл фіксує вивчені технології, архітектурні паттерни та практичні кроки по кожному етапу (спеці) проєкту **Spring Box**.

---

## Етап 0: Підготовка проєкту та AWS Agent Toolkit
- **Підхід:** Spec-Driven Development (SDD) — спочатку фіксуємо специфікацію (контракти, БД, критерії приймання), оновлюємо її статус (`Pending Release` → `In Progress` → `Released`), і лише потім пишемо код.
- **Інфраструктура та інструменти:**
  - Ініціалізація Git-репозиторію для версіонування з першого кроку.
  - Підготовка до роботи з **AWS Free Plan** ($100 стартових кредитів, обмеження без списання реальних коштів) у регіоні `eu-north-1`.
  - Встановлення `uv` та **AWS CLI v2** для підключення **Agent Toolkit for AWS**.

---

## Етап 1: Мікросервісний фундамент — API Gateway, Auth Service, RBAC та React
- **Специфікація:** `specs/stage-1-auth-rbac.md`
- **Статус:** Released (завершено локальний dev-контур + AWS Cognito + RBAC + Next.js + TanStack Query, ~2 год 35 хв)
- **Технології:** Java 27, Spring Boot 4.2, Spring Cloud Gateway (WebFlux), Spring Security (OAuth2 Resource Server / JWT), PostgreSQL (`auth_db`), Flyway, AWS Cognito SDK, Next.js 15 + TypeScript + Tailwind CSS, H2 (PostgreSQL mode для тестів).
- **Паттерни:**
  - *Microservices & Database-per-Service* — винесення `auth-service` (`:8081`) в окремий сервіс зі своєю БД `auth_db`.
  - *API Gateway / BFF Pattern* — єдина точка входу (`api-gateway` на `:8080`), централізована валідація JWT, маршрутизація та CORS.
  - *Layered Architecture* — чітке розділення `Controller → Resource/DTO (Java records) → Service → Repository → Entity`.
  - *RBAC (Role-Based Access Control)* — розмежування доступу для ролей `BUYER`, `SELLER`, `ADMIN` через `@PreAuthorize`.
  - *Stateless JWT Authentication & JIT Provisioning* — перевірка JWT без сесій та автоматичне створення профілю в БД при першому вході.
- **Кроки та нотатки:**
  - Створено Maven multi-module (`pom.xml`), `services/api-gateway` та `services/auth-service`.
  - Налаштовано Flyway-міграцію `V1__init_users_rbac.sql` (з сумісним синтаксисом `TIMESTAMP WITH TIME ZONE` для PostgreSQL та H2).
  - Реалізовано `frontend/` на Next.js 15 + Tailwind CSS у стилі Rozetka (`/`, `/login`, `/register`, `/profile`, `/seller`, `/admin`).
  - Пройдено інтеграційні тести `ApiGatewaySecurityTest` (2/2) та `AuthRbacIntegrationTest` (4/4), а також `next build`.

---

## Етап 2: Catalog Service, медіа та Handling Large Blobs (AWS S3)
- **Специфікація:** `specs/stage-2-catalog-s3.md`
- **Статус:** Released (реалізовано й перевірено E2E в браузері: `catalog-service`, seed-дані, S3 Pre-signed URLs, `ProductGallery` та `HttpOnly` cookies)
- **Технології:** Spring Boot 4.2, PostgreSQL (`catalog_db`), Flyway (`V1__init_catalog.sql`, `V2__seed_catalog.sql`), AWS SDK S3 (`S3Presigner`), Next.js 15 + TanStack Query.
- **Паттерни:**
  - *Handling Large Blobs (Pre-signed URLs)* — великі фото та відео завантажуються з браузера напряму в AWS S3 без проходження через Java-бекенд.
  - *Database-per-Service* — `catalog-service` (`:8082`) має ізольовану БД `catalog_db`.
  - *Media Gallery Pattern* — окрема таблиця `product_media` з підтримкою кількох фото/відео, `is_main` та `sort_order`.

---

## Етап 3: Пошук та Scaling Reads (Redis + PostgreSQL Full-Text Search)
- **Специфікація:** `specs/stage-3-search-scaling-reads.md`
- **Статус:** Pending Release
- **Технології:** Redis (Spring Data Redis / Cache), PostgreSQL Full-Text Search (`tsvector`, `GIN`, `pg_trgm`), Spring Cloud Gateway Rate Limiter.
- **Паттерни:**
  - *Scaling Reads (Cache-Aside + TTL + Cache Invalidation)* — кешування категорій та карток товарів у Redis для розвантаження PostgreSQL.
  - *Full-Text & Trigram Search (`GIN` + `pg_trgm`)* — індексований пошук у PostgreSQL з ранжуванням та виправленням одруківок без окремого пошукового кластера.
- **Що реалізовано на Етапі 3:**
  - *Redis Cache-Aside + Token Bucket Rate Limiting:* кешування сегментів і карток товарів у `catalog-service` (з типізованим `JacksonJsonRedisSerializer`) та обмеження запитів на `api-gateway` (`RequestRateLimiter`).
  - *PostgreSQL FTS (`tsvector` + `GIN`) + `pg_trgm` (`word_similarity`):* швидкий пошук із одруківками (`macbok` → `MacBook Pro 14"`), фасетні фільтри та Keyset / Cursor-пагінація зі складеними B-Tree індексами.
  - *Керування категоріями та SOLID-рефакторинг:* кураторський каталог 25 категорій, модерація `PENDING`-заявок, розділення `CatalogService` на 4 SRP-сервіси (`PublicCatalogService`, `SellerProductService`, `CategoryManagementService`, `StockService`) та окремі UI-компоненти.

## Етап 4 — Order Service, кошик у Redis та Керування залишками
- **Ключові паттерни:**
  - *Cart in Redis Hash (`cart:{buyerSub}`):* швидкий кошик із TTL 7 днів і підтягуванням актуальних цін та залишків із `catalog-service`.
  - *Idempotent Checkout (`Idempotency-Key`):* унікальний ключ `(buyer_sub, idempotency_key)` захищає від дублювання замовлень при повторних кліках.
  - *Dealing with Contention (атомарне списання залишку):* `UPDATE products SET stock_quantity = stock_quantity - :qty WHERE stock_quantity >= :qty` — запобігає overselling при одночасному замовленні останнього товару (`409 Conflict`).

## Етап 5 — Event-Driven Architecture (Kafka), Interaction Service (Cassandra) та Observability
- **Ключові паттерни:**
  - *Transactional Outbox (`order_db.outbox_events`):* атомарне збереження подій `OrderCreated` / `OrderCancelled` у БД разом із замовленням і фонова публікація в Apache Kafka (KRaft) без втрати повідомлень.
  - *Dead-Letter Queue (DLQ):* `DefaultErrorHandler` + `DeadLetterPublishingRecoverer` у `interaction-service` перенаправляє проблемні повідомлення після 3 спроб у `.dlq`.
  - *Scaling Writes (`Apache Cassandra`):* лічильники переглядів, лайки та відгуки покупців пишуться в Cassandra без навантаження на PostgreSQL.
  - *Observability:* `/actuator/prometheus` на всіх сервісах → Prometheus (`:9090`), логи → Loki (`:3100`), візуалізація → Grafana (`:3001`).

## Етап 6 — Внутрішні платежі, Multi-Step Saga (Temporal) та Real-Time Updates (SSE)
- **Ключові паттерни:**
  - *Внутрішній `payment-service` (`payment_db`):* імітація платіжних намірів (`PENDING` → `SUCCEEDED` / `FAILED`) без залежності від зовнішніх платних шлюзів.
  - *Multi-Step Saga (`Temporal` + компенсація):* оркестрація `PENDING_PAYMENT` → `PAID` або автоматична компенсація (`releaseStock` + `CANCELLED`) при відхиленні чи таймауті оплати.
  - *Real-Time Updates (`Server-Sent Events`):* потік `/api/v1/orders/stream` (`SseEmitter` + `EventSource`) оновлює статуси замовлень у браузері миттєво без перезавантаження сторінки.
