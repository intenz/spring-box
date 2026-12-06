# Специфікація Етапу 3: Пошук та Scaling Reads (Redis + PostgreSQL Full-Text Search)

**Статус:** Released  
**Архітектура:** Мікросервісна (`services/api-gateway` + `services/catalog-service` + `frontend`)  
**Інфраструктура (`compose.yaml`):** Redis 7 (`:6379`) + PostgreSQL `catalog_db` (Flyway `V3__fts_indexes.sql`)

---

## 1. Мета етапу
Підготувати каталог **Spring Box** до високого навантаження на читання (паттерн **Scaling Reads**) та додати швидкий повнотекстовий пошук із фасетними фільтрами без зайвих зовнішніх сервісів:
- **Redis (Cache-Aside):** розвантажити PostgreSQL `catalog_db` від повторних `GET`-запитів на категорії та картки товарів.
- **PostgreSQL Full-Text Search (`tsvector` + `GIN` + `pg_trgm`):** замінити повільний `LIKE '%...%'` на індексований повнотекстовий пошук з підтримкою нечіткого збігу (*trigram similarity* для одруківок), фільтрами за ціною/наявністю та сортуванням.
- **API Gateway Rate Limiting:** захист публічних ендпоінтів каталогу через Redis Token Bucket.

---

## 2. Потік читання та кешування
```text
[Next.js] --> [API Gateway :8080 (Redis Rate Limiter)] --> [Catalog Service :8082]
                                                               |               |
                                           (Cache Hit) <-------+               v
                                           [Redis :6379]           [PostgreSQL catalog_db]
                                                                   (GIN tsvector + pg_trgm)
```

### Паттерни, які вивчаємо та впроваджуємо
1. **Cache-Aside (Lazy Loading):**
   - `GET /api/v1/catalog/segments` → ключ `catalog:segments` (TTL **30 хв**).
   - `GET /api/v1/catalog/products/{id}` → ключ `catalog:product:{id}` (TTL **10 хв**).
   - **Cache Invalidation:** при `POST/PATCH/DELETE` товару, категорії чи медіа — видаляємо відповідні ключі в Redis (`@CacheEvict`).
2. **PostgreSQL Full-Text Search & Trigram Indexing:**
   - Міграція `V3__fts_indexes.sql` вмикає розширення `pg_trgm` і додає індексовану `tsvector` колонку (`search_vector` з `title` + `description`) із `GIN`-індексом та триграмний `GIN`-індекс на `title`.
   - Пошук комбінує `websearch_to_tsquery` (точні слова та фрази) і `similarity(title, :q) > 0.2` (знаходить навіть з одруківками, наприклад `macbok` → `MacBook Pro 14"`).

---

## 3. Міграція бази даних (`V3__fts_indexes.sql`)
- Увімкнути `CREATE EXTENSION IF NOT EXISTS pg_trgm;`
- Додати згенеровану або тригерну колонку `search_vector TSVECTOR` для `title` (вага `A`) та `description` (вага `B`).
- Створити індекси:
  - `idx_products_search_vector ON products USING GIN (search_vector)`
  - `idx_products_title_trgm ON products USING GIN (title gin_trgm_ops)`
  - `idx_products_status_created_id ON products (status, created_at DESC, id DESC)` (для keyset-пагінації за новизною)
  - `idx_products_status_cat_price_id ON products (status, category_id, price, id)` (для keyset-пагінації та сортування за ціною)

---

## 4. Сортування та пагінація (Keyset / Cursor Pagination)
- **Чому Keyset Cursor замість `OFFSET`:** звичайний `OFFSET` змушує PostgreSQL перебирати та відкидати всі попередні рядки (`O(N)` на глибоких сторінках), а при додаванні нових товарів сторінки «зсуваються». Keyset-пагінація працює за індексом (`O(log N)` незалежно від глибини сторінки).
- **Підтримувані режими сортування (`sort`):**
  - `newest` (за замовчуванням) — `(created_at DESC, id DESC)`
  - `price_asc` — `(price ASC, id ASC)`
  - `price_desc` — `(price DESC, id DESC)`
  - `relevance` — за релевантністю `ts_rank` + `similarity` (при наявності `q`)
- **Формат курсора та відповіді:**
  - Запит приймає `cursor` (Base64-кодоване значення останнього елемента, наприклад `createdAt|id` або `price|id`) та `limit` (за замовчуванням `20`, макс. `50`).
  - Відповідь повертає `{ items, nextCursor, hasNext }` (для нескінченного скролу або кнопки «Показати ще» на фронтенді).

---

## 5. API Контракти (розширення `catalog-service`)

| Метод | Шлях | Доступ | Опис |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/catalog/products` | Public | Пошук, фільтрація, сортування та cursor-пагінація: `q`, `categoryId`, `segmentId`, `minPrice`, `maxPrice`, `inStock`, `sort` (`newest`, `price_asc`, `price_desc`, `relevance`), `cursor`, `limit` |

*(Для локальних H2-тестів або коли Redis вимкнений, кеш працює через `spring.cache.type=none` або `simple` без падіння тестів).*

---

## 6. Frontend (`frontend/` — Next.js + Tailwind + TanStack Query)
- **Клієнтське кешування (`TanStack Query`):**
  - Налаштувати `staleTime` у `QueryProvider.tsx` / `useQuery` (наприклад, `5 хв` для дерева сегментів/категорій та `30–60 сек` для списку товарів і карток), щоб миттєво віддавати кешовані дані при навігації без зайвих повторних запитів до бекенду.
- **Панель фільтрів, сортування та пагінації на `/`:**
  - Пошуковий рядок із `debounce` (300 мс).
  - Фільтр ціни (`Від` — `До` ₴), чекбокс «Тільки в наявності».
  - Селектор сортування: *За новизною*, *Від дешевих до дорогих*, *Від дорогих до дешевих* (*За релевантністю* — коли введено пошуковий запит).
  - Підвантаження наступної порції товарів через `useInfiniteQuery` + `nextCursor` (кнопка «Показати ще» / *Load more*).

---

## 7. Критерії приймання та тестування
1. **Redis Cache:** повторний виклик `GET /api/v1/catalog/segments` та `GET /api/v1/catalog/products/{id}` віддається з Redis без SQL-запиту; після `PATCH /api/v1/seller/products/{id}` кеш інвалідується.
2. **PostgreSQL FTS:** пошук `macbok` (з одруківкою) знаходить `MacBook Pro 14"`; фільтри `minPrice`/`maxPrice`/`inStock` і сортування працюють коректно.
3. **Keyset Pagination:** запит із `cursor` та `limit` повертає наступну сторінку без дублікатів і пропусків; складені B-Tree індекси використовуються для сортування.
4. **Frontend Cache & E2E в браузері:** пошук на `/`, фільтрація за ціною, сортування та «Показати ще» працюють коректно, а повторне відкриття вже завантажених сегментів/карток використовує кеш `TanStack Query`.

---

## 8. Фактичний час реалізації
- **Перший коміт Етапу 3 (`11f8ce5`):** `2026-12-06 11:27:12 +0200`
- **Останній коміт (`840d00d`):** `2026-12-06 13:23:03 +0200`
- **Загальний інтервал (від першого до останнього коміту):** **1 год 55 хв 51 сек** (включно з Етапом 3, фіксом 401/S3 та системою керування категоріями).
