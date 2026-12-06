# Специфікація Етапу 3: Пошук та Scaling Reads (Redis + PostgreSQL Full-Text Search)

**Статус:** Pending Release  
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
  - `idx_products_price_status ON products (status, price)`

---

## 4. API Контракти (розширення `catalog-service`)

| Метод | Шлях | Доступ | Опис |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/catalog/products` | Public | Пошук та фільтрація: `q`, `categoryId`, `segmentId`, `minPrice`, `maxPrice`, `inStock`, `sort` (`price_asc`, `price_desc`, `newest`, `relevance`) |

*(Для локальних H2-тестів або коли Redis вимкнений, кеш працює через `spring.cache.type=none` або `simple` без падіння тестів).*

---

## 5. Frontend (`frontend/` — Next.js + Tailwind + TanStack Query)
- **Панель фільтрів і сортування на `/`:**
  - Пошуковий рядок із `debounce` (300 мс).
  - Фільтр ціни (`Від` — `До` ₴), чекбокс «Тільки в наявності».
  - Селектор сортування: *За новизною*, *Від дешевих до дорогих*, *Від дорогих до дешевих*.

---

## 6. Критерії приймання та тестування
1. **Redis Cache:** повторний виклик `GET /api/v1/catalog/segments` та `GET /api/v1/catalog/products/{id}` віддається з Redis без SQL-запиту; після `PATCH /api/v1/seller/products/{id}` кеш інвалідується.
2. **PostgreSQL FTS:** пошук `macbok` (з одруківкою) знаходить `MacBook Pro 14"`; фільтри `minPrice`/`maxPrice`/`inStock` і сортування працюють коректно.
3. **E2E в браузері:** пошук на `/`, фільтрація за ціною та сортування відображають точні результати.
