# Discussion: Аудит API-контрактів, Query-об'єктів та структури DTO

**Статус:** Released  
**Дата:** 12.12.2026  
**Пов'язані сервіси:** `catalog-service`, `order-service`, `payment-service`, `auth-service`, `interaction-service`

---

## 1. Контекст і мета рев'ю
Під час рев'ю контролерів та моделей даних виникли три питання:
1. Чи є повернення DTO напряму vs `ResponseEntity<DTO>` best practice?
2. Чи потрібно групувати повторювані `@RequestParam` у спеціальні query-об'єкти?
3. Як краще організувати Request/Response DTO, щоб вони легко читались і не дублювались по сервісах?

---

## 2. Результати аудиту всіх мікросервісів

### 2.1. `ResponseEntity<DTO>` vs пряме повернення DTO
- У жодному сервісі JPA `*Entity` не повертаються напряму з контролерів — всюди використовуються DTO/`record`.
- **Поточна практика в проєкті є коректною:**
  - `ResponseEntity<T>` використовується там, де статус або заголовки визначаються динамічно:
    - `OrderController.createOrder` (`201 Created` при створенні vs `200 OK` при ідемпотентному повторі)
    - `PaymentController.createIntent` (`201 Created` vs `200 OK`)
    - `InteractionController.recordView` (`202 Accepted`)
    - `AuthController` (встановлення `HttpOnly` cookie через `Set-Cookie`)
  - У решті ендпоінтів зі статичним статусом (`200`, `201`, `204`) використовується пряме повернення DTO у поєднанні з `@ResponseStatus(...)`. Переписувати всі методи на `ResponseEntity` не потрібно.

### 2.2. Проблемні місця, які потребують оновлення
1. **`catalog-service` — 9 окремих `@RequestParam` у `PublicCatalogController.listProducts`:**
   - Параметри `q`, `categoryId`, `segmentId`, `minPrice`, `maxPrice`, `inStock`, `sort`, `cursor`, `limit` передаються окремо через контролер → `PublicCatalogService` → `ProductRepositoryCustom`.
   - **Рішення:** об'єднати в один query-об'єкт `ProductSearchFilter` з дефолтними значеннями (`sort = "newest"`, `limit = 20`) та валідацією. Spring MVC автоматично біндить query-параметри GET-запиту на поля record/класу без змін зовнішнього HTTP-контракту.
2. **`catalog-service` — монолітні класи-обгортки `CatalogDtos` і `CatalogRequests`:**
   - Усі 6 response-рекордів і 10 request-рекордів складені в два великі файли, що ускладнює навігацію та імпорти.
   - **Рішення:** винести кожен доменний набір DTO у згрупований файл у `dev.springbox.catalog.dto` (`CategoryDtos`, `ProductDtos`, `MediaDtos`, `StockDtos`), щоб не тримати ані два гігантські файли, ані 17 окремих дрібних файлів.
3. **`order-service` та `payment-service` — публічні API DTO вкладені всередину сервісів і контролерів:**
   - В `order-service` рекорди `CreateOrderRequest`, `CreateOrderResult`, `OrderItemResponse`, `OrderResponse` оголошені всередині `OrderService`; `CartItemResponse`, `CartResponse` — всередині `CartService`; `PaymentResultRequest`, `UpdateOrderStatusRequest`, `UpdateCartItemRequest` — всередині контролерів.
   - В `payment-service` рекорди `CreatePaymentIntentRequest`, `PaymentResource`, `CreatePaymentIntentResult` оголошені всередині `PaymentService`.
   - **Рішення:** винести публічні Request/Response DTO в згруповані доменні файли: `dev.springbox.order.dto` (`OrderDtos`, `CartDtos`) та `dev.springbox.payment.dto` (`PaymentDtos`).

### 2.3. Сервіси, які вже відповідають стандарту
- **`auth-service`**: усі DTO винесені в окремі файли (`auth/dto/*`, `user/dto/*`), `@RequestParam` не зловживають.
- **`interaction-service`**: усі DTO винесені в окремі файли (`model/*`), параметри мінімальні (`cursor`, `limit`).

---

## 3. План реалізації
1. Рефакторинг `catalog-service`:
   - Створити `ProductSearchFilter` (у `ProductDtos`) та оновити `PublicCatalogController`, `PublicCatalogService`, `ProductRepositoryCustom`, `ProductRepositoryImpl`.
   - Розбити `CatalogDtos` та `CatalogRequests` на 4 доменні файли в `dev.springbox.catalog.dto`: `CategoryDtos`, `ProductDtos`, `MediaDtos`, `StockDtos`.
2. Рефакторинг `order-service`:
   - Винести DTO з `OrderService`, `CartService`, `OrderController`, `SellerOrderController`, `CartController` у `dev.springbox.order.dto` (`OrderDtos`, `CartDtos`).
3. Рефакторинг `payment-service`:
   - Винести DTO з `PaymentService` у `dev.springbox.payment.dto` (`PaymentDtos`).
4. Прогнати `mvn test` для `catalog-service`, `order-service`, `payment-service`, щоб підтвердити зворотну сумісність API-контрактів і проходження всіх тестів.
