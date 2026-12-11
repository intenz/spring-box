# Специфікація Етапу 6: Внутрішні платежі, Multi-Step Saga (Temporal) та Real-Time Updates

**Статус:** Released  
**Архітектура:** Мікросервісна (`services/api-gateway` + `services/payment-service` + `services/order-service` + `services/catalog-service` + `frontend`)  
**Інфраструктура (`compose.yaml`):** PostgreSQL `payment_db` (`:5432`) + Temporal Server (`:7233`, UI `:8088`) + Apache Kafka (`:9092`)

---

## 1. Мета етапу
Побудувати надійний багатокроковий процес оплати й оновлення статусів у реальному часі **без підключення зовнішніх платних API (Stripe / LiqPay)** — уся платіжна черга та підтвердження живуть у нашій внутрішній системі:
- **Внутрішній `payment-service` (`:8085` + `payment_db`):** зберігає заявки користувачів на оплату (`PaymentIntent`), дозволяє користувачу натиснути «Оплатити» / «Симулювати збій» або адміну/системі підтвердити оплату.
- **Temporal Saga (`OrderCheckoutWorkflow`):** оркеструє кроки `ReserveStock` → `AwaitPayment` (із таймаутом) → `ConfirmOrder`, і автоматично запускає компенсацію (`ReleaseStock` + `CancelOrder`), якщо оплата не відбулась або відхилена.
- **Real-Time Updates (SSE / WebSockets):** миттєво оновлює статус оплати й замовлення на `/orders` та `/seller` без оновлення сторінки.

---

## 2. Потік Saga та Real-Time оновлень
```text
[Next.js /checkout, /payments] ---> [API Gateway :8080] ---> [Order Service :8083]
                                                                    |
                                                            (Start Workflow)
                                                                    v
                                                          [Temporal Server :7233]
                                                           /        |         \
                                          1. ReserveStock /   2. AwaitPayment  \ 3. Compensate (if fail)
                                                         v          v           v
                                            [Catalog :8082]  [Payment :8085]  [Kafka -> SSE Push]
```

### Паттерни, які вивчаємо та впроваджуємо
1. **Внутрішня платіжна система (`payment-service` без зовнішнього Stripe API):**
   - Коли користувач обирає онлайн-оплату, створюється запис у `payment_db` (`status = PENDING`).
   - Користувач бачить внутрішню сторінку/модалку оплати з кнопками **«Підтвердити оплату»** (переводить у `SUCCEEDED` та шле сигнал у Temporal / подію в `payment.events`) або **«Відхилити / Скасувати»** (переводить у `FAILED` і запускає компенсацію).
   - Підтримка **Idempotency-Key** на повторні спроби оплати.
2. **Multi-Step Processes (Temporal Saga):**
   - `OrderCheckoutWorkflow` координує дії між сервісами та гарантує консистентність навіть при падінні воркерів чи таймауті оплати (наприклад, 15 хв).
   - При неуспіху автоматично викликає компенсуючі активності (`releaseStock`, `cancelOrder`).
3. **Real-Time Updates (SSE / WebSockets):**
   - Ендпоінт `GET /api/v1/orders/stream` (Server-Sent Events) або WebSocket, підписаний на Kafka-події `order.events` / `payment.events`, пушить зміни статусу в браузер у реальному часі.

---

## 3. База даних `payment_db` (`V1__init_payments.sql`)
- **`payments`:** `id (UUID PK)`, `order_id (UUID UNIQUE)`, `buyer_sub`, `amount (NUMERIC 12,2)`, `currency`, `status (PENDING | SUCCEEDED | FAILED | REFUNDED)`, `idempotency_key (UNIQUE)`, `created_at`, `updated_at`.

---

## 4. API Контракти (`payment-service` та real-time через `api-gateway`)

| Метод | Шлях | Доступ | Опис |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/payments/intents` | Authenticated | Створити внутрішній платіжний намір для `orderId` |
| `GET` | `/api/v1/payments/order/{orderId}` | Owner / Admin | Отримати статус оплати замовлення |
| `POST` | `/api/v1/payments/{id}/confirm` | Owner / Admin | Підтвердити внутрішню оплату (`PENDING` → `SUCCEEDED` + сигнал у Temporal) |
| `POST` | `/api/v1/payments/{id}/fail` | Owner / Admin | Відхилити оплату (`PENDING` → `FAILED` + запуск компенсації Saga) |
| `GET` | `/api/v1/orders/stream` | Authenticated | SSE-потік оновлень статусів замовлень у реальному часі |

---

## 5. Frontend (`frontend/` — Next.js + Tailwind + TanStack Query)
- **Внутрішній платіжний екран (`/payments/[orderId]` або модалка після `/checkout`):**
  - Показує суму, номер замовлення та кнопки «Підтвердити оплату» / «Скасувати оплату» (імітація checkout без зовнішнього Stripe).
- **Real-Time статус на `/orders` і `/seller`:**
  - Підписка через `EventSource` на `/api/v1/orders/stream` автоматично оновлює бейджі статусів (`PENDING_PAYMENT` → `PAID` → `PROCESSING` → `SHIPPED`) без `F5`.

---

## 6. Критерії приймання та тестування
1. **Happy Path Saga:** створення замовлення → оплата на внутрішньому екрані → статус автоматично стає `PAID`, а на `/orders` оновлюється в реальному часі без перезавантаження.
2. **Compensation Saga:** при відхиленні або таймауті оплати Temporal автоматично скасовує замовлення і повертає `stockQuantity` у `catalog-service`.
3. **E2E в браузері:** повний цикл від оформлення до внутрішньої оплати та real-time оновлення статусу.

---

## 7. Фактичний час реалізації
- **Перший коміт Етапу 6 (`c53e62f`):** `2026-12-11 15:15:06 +0200` (специфікація)
- **Останній кодовий коміт (`36be9fd`):** `2026-12-11 15:23:31 +0200`
- **Загальний інтервал (від першого до останнього коміту):** **8 хв 25 сек** (плюс повне E2E-тестування в браузері Happy Path, Compensation Path і Live SSE).
