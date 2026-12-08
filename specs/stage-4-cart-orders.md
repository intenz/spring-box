# Специфікація Етапу 4: Кошик, Оформлення замовлень та Керування залишками

**Статус:** Released  
**Архітектура:** Мікросервісна (`services/api-gateway` + `services/order-service` + `services/catalog-service` + `frontend`)  
**Інфраструктура (`compose.yaml`):** Redis 7 (`:6379`) + PostgreSQL `order_db` (Flyway `V1__init_orders.sql`)

---

## 1. Мета етапу
Перетворити вітрину **Spring Box** на повноцінний цикл покупки:
- **Кошик у Redis:** швидке збереження та оновлення кошика авторизованого користувача без зайвого навантаження на PostgreSQL.
- **Оформлення замовлення (Checkout) та Ідемпотентність:** безпечне створення замовлення з перевіркою актуальних цін і захистом від дублікатів (`Idempotency-Key`).
- **Атомарне списання/повернення залишків:** узгоджена взаємодія `order-service` ↔ `catalog-service`, щоб два покупці не змогли купити останній товар одночасно.
- **Історія та статуси замовлень:** перегляд замовлень покупцем (`/orders`) та обробка замовлень продавцем (`/seller`).

---

## 2. Потік оформлення замовлення
```text
[Next.js /cart, /checkout]
        |
        v
[API Gateway :8080] ---> [Order Service :8083]
                                |         |
             (Cart / Idemp.) <--+         +--> [Catalog Service :8082]
             [Redis :6379]                     (Reserve / Release stock)
                                |
                                v
                     [PostgreSQL order_db]
```

### Паттерни, які вивчаємо та впроваджуємо
1. **Redis Cart (`cart:{userSub}`):**
   - Зберігає `productId -> quantity` із TTL **7 днів**.
   - При читанні кошика `order-service` підтягує актуальні назву, фото, ціну та `stockQuantity` із `catalog-service`.
2. **Idempotent Checkout (`Idempotency-Key`):**
   - `POST /api/v1/orders` приймає заголовок `Idempotency-Key` (UUID із фронтенду).
   - Повторний запит із тим самим ключем повертає вже створене замовлення без повторного списання залишків.
3. **Optimistic / Atomic Stock Check (`catalog-service`):**
   - Атомарне SQL-оновлення `UPDATE products SET stock_quantity = stock_quantity - :qty WHERE id = :id AND stock_quantity >= :qty AND status = 'ACTIVE'` (захист від overselling).
   - Якщо одного з товарів не вистачає — транзакція відкочується, повертається `409 Conflict` із деталями.
4. **Order State Machine:**
   - Статуси: `NEW` (або `PENDING_PAYMENT`) → `PAID` → `PROCESSING` → `SHIPPED` → `DELIVERED` / `CANCELLED`.
   - При `CANCELLED` (до відправки) — залишки повертаються в `catalog-service`.

---

## 3. База даних `order_db` (`V1__init_orders.sql`)
- **`orders`:** `id (UUID PK)`, `buyer_sub`, `status`, `total_amount`, `currency`, `shipping_address`, `recipient_name`, `recipient_phone`, `payment_method`, `idempotency_key (UNIQUE)`, `created_at`, `updated_at`.
- **`order_items`:** `id (UUID PK)`, `order_id (FK -> orders)`, `product_id`, `seller_sub`, `title_snapshot`, `price_snapshot`, `quantity`, `line_total`.

---

## 4. API Контракти

### Кошик та Замовлення (`order-service` через `api-gateway`)
| Метод | Шлях | Доступ | Опис |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/cart` | Authenticated | Отримати кошик з актуальними цінами та залишками |
| `PUT` | `/api/v1/cart/items/{productId}` | Authenticated | Додати або змінити кількість товару в кошику |
| `DELETE` | `/api/v1/cart/items/{productId}` | Authenticated | Видалити товар із кошика |
| `DELETE` | `/api/v1/cart` | Authenticated | Очистити кошик |
| `POST` | `/api/v1/orders` | Authenticated | Створити замовлення з кошика (`Idempotency-Key`, адреса, спосіб оплати) |
| `GET` | `/api/v1/orders/my` | Authenticated | Список замовлень поточного покупця |
| `GET` | `/api/v1/orders/{id}` | Owner / Admin | Деталі замовлення |
| `POST` | `/api/v1/orders/{id}/cancel` | Owner / Admin | Скасувати замовлення і повернути залишки |
| `GET` | `/api/v1/seller/orders` | `SELLER`, `ADMIN` | Замовлення, що містять товари продавця |
| `PATCH` | `/api/v1/seller/orders/{id}/status` | `SELLER`, `ADMIN` | Оновити статус виконання (`PROCESSING`, `SHIPPED`, `DELIVERED`) |

### Внутрішній контракт залишків (`catalog-service`)
- `POST /api/v1/internal/stock/reserve` — атомарне резервування/списання позицій для замовлення.
- `POST /api/v1/internal/stock/release` — повернення залишків при скасуванні або відкаті.

---

## 5. Frontend (`frontend/` — Next.js + Tailwind + TanStack Query)
- **Кошик:** активна кнопка кошика в шапці з бейджем кількості, кнопка **«Купити»** на картках товарів (`/`) і сторінці товару (`/products/[id]`), сторінка або drawer `/cart`.
- **Checkout (`/checkout`):** форма доставки (ім'я, телефон, адреса/відділення), вибір способу оплати (накладений платіж / онлайн-тест), генерація `Idempotency-Key`.
- **Замовлення (`/orders` і вкладка в `/seller`):** історія замовлень покупця зі статусами й кнопкою скасування, а для продавця — перелік вхідних замовлень зі зміною статусу.

---

## 6. Критерії приймання та тестування
1. **Cart in Redis:** додавання/оновлення/видалення товарів зберігається в Redis і переживає перезавантаження сторінки.
2. **Idempotency & Concurrency:** повторний `POST /api/v1/orders` з тим самим `Idempotency-Key` не створює дублікат; замовлення більше наявної кількості повертає `409 Conflict`.
3. **Stock Rollback:** скасування замовлення повертає `stockQuantity` у `catalog-service` та очищає кеш `catalog:product`.
4. **E2E в браузері:** покупець додає товар у кошик на `/`, оформлює замовлення на `/checkout`, бачить його в `/orders`, а продавець змінює статус у `/seller`.

---

## 7. Фактичний час реалізації
- **Перший коміт Етапу 4 (`99e4b77`):** `2026-12-07 13:14:50 +0200`
- **Останній коміт (`d008331`):** `2026-12-07 13:51:19 +0200`
- **Загальний інтервал (від першого до останнього коміту):** **36 хв 29 сек** (від специфікації до повного E2E у браузері та валідації форми).
