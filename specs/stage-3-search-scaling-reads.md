# Специфікація Етапу 3: Пошук та Scaling Reads (Redis + Elasticsearch)

**Статус:** Pending Release  
**Архітектура:** Мікросервісна (`services/api-gateway` + `services/catalog-service` + `frontend`)  
**Інфраструктура (`compose.yaml`):** Redis 7 (`:6379`) + Elasticsearch 8 (`:9200`)

---

## 1. Мета етапу
Підготувати каталог **Spring Box** до високого навантаження на читання (паттерн **Scaling Reads**) та додати швидкий повнотекстовий пошук із фасетними фільтрами як у Rozetka:
- **Redis (Cache-Aside):** розвантажити PostgreSQL `catalog_db` від повторних `GET`-запитів на категорії та картки товарів.
- **Elasticsearch:** замінити повільний SQL `LIKE '%...%'` на швидкий повнотекстовий пошук із підтримкою одруківок (*fuzzy search*), фільтрами за ціною/атрибутами/наявністю та сортуванням.
- **API Gateway Rate Limiting:** захист публічних ендпоінтів каталогу через Redis Token Bucket.

---

## 2. Потік читання та індексації
```text
[Next.js] --> [API Gateway :8080 (Redis Rate Limiter)] --> [Catalog Service :8082]
                                                               |       |        |
                                           (Cache Hit) <-------+       |        +--> [Elasticsearch :9200] (пошук/фільтри)
                                           [Redis :6379]               v
                                                               [PostgreSQL catalog_db] (Source of Truth)
```

### Паттерни, які вивчаємо та впроваджуємо
1. **Cache-Aside (Lazy Loading):**
   - `GET /api/v1/catalog/segments` → ключ `catalog:segments` (TTL **30 хв**).
   - `GET /api/v1/catalog/products/{id}` → ключ `catalog:product:{id}` (TTL **10 хв**, але Pre-signed S3 URL генеруються свіжими або кешуються з TTL < 10 хв).
   - **Cache Invalidation:** при `POST/PATCH/DELETE` товару, категорії чи медіа — видаляємо відповідні ключі в Redis (`@CacheEvict`).
2. **CQRS / Read Model Projection (PostgreSQL → Elasticsearch):**
   - PostgreSQL залишається *Source of Truth*, а Elasticsearch — спеціалізованою *Read Model* для пошуку.
   - При створенні/оновленні/видаленні товару документ синхронізується в індекс `products`.
   - Адмін-ендпоінт `POST /api/v1/admin/search/reindex` для повної переіндексації з PostgreSQL.

---

## 3. Індекс Elasticsearch (`products`)
Поля документа `ProductDocument`:
- `id` (`keyword`)
- `title` (`text` + `keyword` для сортування)
- `description` (`text`)
- `categoryId` (`keyword`), `segmentId` (`keyword`)
- `price` (`scaled_float` / `double`), `currency` (`keyword`)
- `stockQuantity` (`integer`), `inStock` (`boolean`)
- `status` (`keyword`)
- `mainImageUrl` (`keyword`), `mediaCount` (`integer`)
- `createdAt` (`date`)

---

## 4. API Контракти (розширення `catalog-service`)

| Метод | Шлях | Доступ | Опис |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/catalog/products` | Public | Пошук через Elasticsearch: `q`, `categoryId`, `segmentId`, `minPrice`, `maxPrice`, `inStock`, `sort` (`price_asc`, `price_desc`, `newest`) |
| `POST` | `/api/v1/admin/search/reindex` | `ADMIN` | Повна переіндексація всіх активних товарів із PostgreSQL в Elasticsearch |

*(Якщо Elasticsearch вимкнений у локальних unit-тестах, `SearchService` має чистий fallback-інтерфейс або працює через Testcontainers/mock).*

---

## 5. Frontend (`frontend/` — Next.js + Tailwind + TanStack Query)
- **Панель фільтрів і сортування на `/`:**
  - Пошуковий рядок із `debounce` (300 мс) + виправлення одруківок.
  - Фільтр ціни (`Від` — `До` ₴), чекбокс «Тільки в наявності».
  - Селектор сортування: *За новизною*, *Від дешевих до дорогих*, *Від дорогих до дешевих*.
- **Керування індексом у `/admin`:** кнопка «Переіндексувати пошук» (`POST /api/v1/admin/search/reindex`).

---

## 6. Критерії приймання та тестування
1. **Redis Cache:** повторний виклик `GET /api/v1/catalog/segments` та `GET /api/v1/catalog/products/{id}` віддається з Redis без SQL-запиту; після `PATCH /api/v1/seller/products/{id}` кеш інвалідується.
2. **Elasticsearch Search:** пошук `macbok` (з одруківкою) знаходить `MacBook Pro 14"`; фільтри `minPrice`/`maxPrice`/`inStock` і сортування працюють коректно.
3. **E2E в браузері:** пошук на `/`, фільтрація за ціною та сортування відображають точні результати.
