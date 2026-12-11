# Специфікація Етапу 5: Event-Driven Architecture (Kafka), Interaction Service (Cassandra) та Observability (Grafana)

**Статус:** Released  
**Архітектура:** Мікросервісна (`services/api-gateway` + `services/interaction-service` + `services/order-service` + `services/catalog-service` + `frontend`)  
**Інфраструктура (`compose.yaml`):** Apache Kafka (KRaft `:9092`) + Apache Cassandra (`:9042`) + Prometheus (`:9090`) + Loki (`:3100`) + Grafana (`:3001`)

---

## 1. Мета етапу
Перевести критичні бізнес-процеси на надійну асинхронну взаємодію (**Event-Driven Architecture**), додати соціальну активність покупців (**Scaling Writes**) та побудувати повноцінний моніторинг мікросервісів:
- **Apache Kafka (KRaft):** надійний обмін подіями (`OrderCreated`, `OrderCancelled`, `ProductViewed`, `ProductLiked`) із підтримкою consumer groups, replay та **Dead-Letter Queue (DLQ)**.
- **Transactional Outbox (`order-service`):** гарантія доставки подій замовлень у Kafka без втрати повідомлень при збоях.
- **Interaction Service (`:8084` + Apache Cassandra):** високонавантажені лічильники переглядів, лайки та відгуки/рейтинги товарів.
- **Observability Stack:** збір метрик (`/actuator/prometheus` → **Prometheus**) та логів (**Loki**) з візуалізацією в **Grafana**.

---

## 2. Потік подій та моніторингу
```text
[Next.js :3000] ---> [API Gateway :8080] ---> [Interaction Service :8084] ---> [Cassandra :9042]
                             |                            ^
                             v                            | (Kafka consumer)
                    [Order Service :8083] ---> [Apache Kafka :9092] ---> [DLQ: *.dlq]
                    (order_db + Outbox)                   ^
                                                          |
[All Spring Services /actuator/prometheus] ---> [Prometheus :9090] ---> [Grafana :3001]
[Service Logs] --------------------------------> [Loki :3100] ---------> [Grafana :3001]
```

### Паттерни, які вивчаємо та впроваджуємо
1. **Transactional Outbox (`order-service`):**
   - При створенні чи скасуванні замовлення подія записується в таблицю `outbox_events` (`order_db`) у межах тієї самої SQL-транзакції.
   - Фоновий планувальник/relay публікує невідправлені події в топік `order.events` і позначає їх як `SENT`.
2. **Apache Kafka & Dead-Letter Queue (DLQ):**
   - Топіки: `order.events`, `catalog.interactions`, `order.events.dlq`.
   - `DefaultErrorHandler` + `DeadLetterPublishingRecoverer`: після 3 невдалих спроб обробки повідомлення потрапляє у `.dlq` топік без блокування партиції.
3. **Scaling Writes (`interaction-service` + Cassandra):**
   - Перегляди та лайки товарів записуються асинхронно через Kafka в **Cassandra** (partition key `product_id`), щоб не навантажувати PostgreSQL `catalog_db`.
   - Відгуки покупців (`rating 1..5`, `comment`) зберігаються з перевіркою авторизованого користувача.
4. **Observability (Micrometer + Prometheus + Loki + Grafana):**
   - Кожен Java-сервіс експонує `/actuator/prometheus`.
   - Grafana (`:3001`, щоб не займати `:3000` Next.js) має готові provisioned-дашборди: HTTP RPS / p95 latency, Kafka lag, Redis cache hit ratio, помилки та логи з Loki.

---

## 3. Схеми даних

### `order_db` (Flyway `V2__outbox_events.sql`)
- **`outbox_events`:** `id (UUID PK)`, `aggregate_type`, `aggregate_id`, `event_type`, `payload_json`, `status (PENDING | SENT)`, `created_at`, `sent_at`.

### Cassandra `interaction_ks`
- **`product_stats`:** `product_id UUID PRIMARY KEY`, `views_count COUNTER`, `likes_count COUNTER`.
- **`product_likes`:** `product_id UUID`, `user_sub TEXT`, `created_at TIMESTAMP`, `PRIMARY KEY (product_id, user_sub)`.
- **`product_reviews`:** `product_id UUID`, `review_id TIMEUUID`, `user_sub TEXT`, `author_name TEXT`, `rating INT`, `comment TEXT`, `created_at TIMESTAMP`, `PRIMARY KEY (product_id, review_id)` із `CLUSTERING ORDER BY (review_id DESC)`.

---

## 4. API Контракти (`interaction-service` через `api-gateway`)

| Метод | Шлях | Доступ | Опис |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/interactions/products/{productId}/stats` | Public | Отримати кількість переглядів, лайків, середній рейтинг і кількість відгуків (плюс `likedByMe`, якщо є JWT) |
| `POST` | `/api/v1/interactions/products/{productId}/view` | Public | Надіслати подію `ProductViewed` у Kafka (не блокує UI) |
| `POST` | `/api/v1/interactions/products/{productId}/like` | Authenticated | Поставити / зняти лайк (перемикач + подія в Kafka) |
| `GET` | `/api/v1/interactions/products/{productId}/reviews` | Public | Список відгуків товару |
| `POST` | `/api/v1/interactions/products/{productId}/reviews` | Authenticated | Додати відгук (`rating` 1–5, `comment`) |

---

## 5. Frontend (`frontend/` — Next.js + Tailwind + TanStack Query)
- **Картка товару (`/`) та сторінка товару (`/products/[id]`):**
  - Іконка лайка ❤️ з лічильником, лічильник переглядів 👁️ та середній рейтинг ⭐.
  - Автоматичний виклик `POST .../view` при відкритті `/products/[id]`.
- **Блок відгуків на `/products/[id]`:**
  - Список відгуків покупців + форма додавання нового відгуку (оцінка 1–5 + коментар) для авторизованих користувачів.

---

## 6. Критерії приймання та тестування
1. **Kafka + Outbox:** при створенні замовлення в `order-service` запис з'являється в `outbox_events` і потрапляє в топік `order.events`; при штучному збої консюмера повідомлення переходить у `order.events.dlq`.
2. **Cassandra Scaling Writes:** `POST .../view` і `POST .../like` оновлюють лічильники в Cassandra, а `GET .../stats` і `GET .../reviews` повертають актуальні дані.
3. **Observability:** Prometheus збирає метрики з усіх сервісів (`UP`), у Grafana на `:3001` відображаються графіки запитів і логи з Loki.
4. **E2E в браузері:** перегляд товару збільшує лічильник, лайк перемикається, а новий відгук одразу з'являється на `/products/[id]`.

---

## 7. Фактичний час реалізації
- **Перший коміт Етапу 5 (`4f93d71`):** `2026-12-10 11:33:51 +0200` (специфікація)
- **Кодові коміти (`d22227c` → `6e6818c`):** `2026-12-11 14:45:22` → `2026-12-11 15:06:17 +0200` (**20 хв 55 сек** активної реалізації коду + сидер на 1050 товарів і велике E2E-тестування).
