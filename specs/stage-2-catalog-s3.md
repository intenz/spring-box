# Специфікація Етапу 2: Catalog Service, Категорії, Сегменти та Handling Large Blobs (AWS S3)

**Статус:** Released  
**Архітектура:** Мікросервісна (`services/api-gateway` + `services/catalog-service` + `frontend`)  
**Порт сервісу:** `8082`  
**База даних:** PostgreSQL `catalog_db` (Database-per-Service + Flyway)  
**Фактичний час реалізації (під ключ, 05.12.2026):**
- Специфікація + `catalog-service` + `catalog_db` (Flyway + seed) + `ProductGallery` + `/seller` + тести: **~19 хв** (12:02–12:21)
- Тестування в браузері + перехід на `HttpOnly` cookies (`specs/discussions/jwt-security.md`): **~24 хв** (12:24–12:48)
- Інтеграція реального AWS S3 (`amzn-s3-box-spring`, CORS, `ProcessCredentialsProvider`, Pre-signed `GET`/`PUT`): **~32 хв** (13:08–13:40)
- **Разом (за часом комітів `8eb9343` → `7e647ef`):** **1 год 39 хв** (`12:03:43` – `13:42:22`)

---

## 1. Мета етапу
Побудувати каталог товарів маркетплейсу **Spring Box** та навчитися працювати з великими медіафайлами в хмарі через паттерн **Handling Large Blobs (AWS S3 Pre-signed URLs)**:
- **Сегменти та категорії:** ієрархічна структура каталогу (наприклад, *Електроніка → Ноутбуки та комп'ютери*).
- **Панель продавця (`SELLER`):** створення, редагування та публікація товарів із технічними характеристиками (`JSONB`), ціною та залишками.
- **Завантаження фото та відео:** прямий upload з браузера (Next.js) в **AWS S3** без навантаження на Java-бекенд.
- **Вітрина покупця (`/` та `/products/[id]`):** перегляд каталогу в стилі Rozetka, фільтрація за сегментами/категоріями, картка товару з галереєю.

---

## 2. Налаштування AWS S3 (ручний крок перед тестуванням медіа)
1. Створити S3 Bucket (наприклад, `springbox-media-dev` у регіоні `eu-north-1`).
2. Налаштувати **CORS** на бакеті (дозволити `PUT`, `GET`, `HEAD` з `http://localhost:3000`).
3. Налаштувати **Bucket Policy / Public Read** (або CloudFront OAC) для читання завантажених фото/відео товарів.
4. Переконатися, що локальний AWS-профіль (`aws login`) має права `s3:PutObject`, `s3:GetObject`, `s3:DeleteObject` для генерації Pre-signed URLs.
*(Для офлайн-тестів та автотестів буде доступний локальний mock/stub режим без звернення до AWS).*

---

## 3. Паттерн Handling Large Blobs (Pre-signed URLs)
```text
1. [Next.js] --(POST /api/v1/seller/media/presign)--> [API Gateway :8080] --> [Catalog Service :8082]
2. [Catalog Service] --(AWS SDK S3Presigner)--> генерує тимчасовий PUT URL (TTL 10 хв)
3. [Next.js] --(PUT напряму в S3, минаючи бекенд!)--> [AWS S3 Bucket]
4. [Next.js] --(POST /api/v1/seller/products/{id}/media)--> зберігає s3Key + publicUrl у catalog_db
```
**Чому так у продакшні:** великі фото та відео (5–100 МБ) не проходять через `api-gateway` і `catalog-service`, тому не забивають RAM та пули потоків Java-сервісів.

---

## 4. Схема бази даних `catalog_db` (`services/catalog-service`)

Міграція `src/main/resources/db/migration/V1__init_catalog.sql`:

```sql
CREATE TABLE segments (
    id         UUID PRIMARY KEY,
    name       VARCHAR(120) NOT NULL UNIQUE,
    slug       VARCHAR(120) NOT NULL UNIQUE,
    sort_order INT NOT NULL DEFAULT 0
);

CREATE TABLE categories (
    id         UUID PRIMARY KEY,
    segment_id UUID NOT NULL REFERENCES segments(id),
    name       VARCHAR(120) NOT NULL,
    slug       VARCHAR(120) NOT NULL UNIQUE,
    sort_order INT NOT NULL DEFAULT 0
);

CREATE TABLE products (
    id             UUID PRIMARY KEY,
    seller_sub     VARCHAR(128) NOT NULL,
    category_id    UUID NOT NULL REFERENCES categories(id),
    title          VARCHAR(255) NOT NULL,
    slug           VARCHAR(255) NOT NULL UNIQUE,
    description    TEXT,
    price          NUMERIC(12, 2) NOT NULL CHECK (price >= 0),
    currency       VARCHAR(3) NOT NULL DEFAULT 'UAH',
    stock_quantity INT NOT NULL DEFAULT 0 CHECK (stock_quantity >= 0),
    attributes     JSONB NOT NULL DEFAULT '{}'::jsonb,
    status         VARCHAR(32) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('DRAFT', 'ACTIVE', 'ARCHIVED')),
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE TABLE product_media (
    id         UUID PRIMARY KEY,
    product_id UUID NOT NULL REFERENCES products(id) ON DELETE CASCADE,
    s3_key     VARCHAR(512) NOT NULL,
    url        VARCHAR(1024) NOT NULL,
    media_type VARCHAR(16) NOT NULL CHECK (media_type IN ('IMAGE', 'VIDEO')),
    is_main    BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order INT NOT NULL DEFAULT 0
);

CREATE INDEX idx_products_category ON products(category_id);
CREATE INDEX idx_products_seller ON products(seller_sub);
```

---

## 5. API Контракти (через API Gateway `:8080`)

### Публічний каталог (`/api/v1/catalog/**` — без JWT)
| Метод | Шлях | Доступ | Опис |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/catalog/segments` | Public | Список сегментів із вкладеними категоріями |
| `GET` | `/api/v1/catalog/products` | Public | Пагінований список активних товарів (фільтр по `categoryId`, `segmentId`, `q`) |
| `GET` | `/api/v1/catalog/products/{id}` | Public | Детальна картка товару (опис, характеристики, фото/відео) |

### Панель продавця (`/api/v1/seller/**` — `SELLER` або `ADMIN`)
| Метод | Шлях | Доступ | Опис |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/seller/products` | `SELLER`, `ADMIN` | Список власних товарів продавця (`seller_sub` з JWT) |
| `POST` | `/api/v1/seller/products` | `SELLER`, `ADMIN` | Створення товару |
| `PATCH` | `/api/v1/seller/products/{id}` | `SELLER` (власник), `ADMIN` | Оновлення товару |
| `DELETE` | `/api/v1/seller/products/{id}` | `SELLER` (власник), `ADMIN` | Видалення/архівація товару |
| `POST` | `/api/v1/seller/media/presign` | `SELLER`, `ADMIN` | Отримання S3 Pre-signed `PUT` URL (`fileName`, `contentType`, `mediaType`) |
| `POST` | `/api/v1/seller/products/{id}/media` | `SELLER` (власник), `ADMIN` | Прив'язка завантаженого медіа (`s3Key`, `url`, `mediaType`, `isMain`) до товару |

### Адміністрування довідників (`/api/v1/admin/**` — `ADMIN`)
| Метод | Шлях | Доступ | Опис |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/admin/segments` | `ADMIN` | Додавання сегмента |
| `POST` | `/api/v1/admin/categories` | `ADMIN` | Додавання категорії до сегмента |

---

## 6. Frontend (`frontend/` — Next.js + Tailwind + TanStack Query)
- **`/` (Вітрина):** лівий сайдбар із реальними сегментами/категоріями, сітка карток товарів (головне фото `isMain`, назва, ціна, наявність), фільтрація та пошук.
- **`/products/[id]` (Сторінка товару + компонент `ProductGallery`):**
  - **Головна сцена:** велике активне зображення або `<video>`-плеєр (за замовчуванням елемент з `isMain = true` або найменшим `sortOrder`).
  - **Стрічка мініатюр (thumbnails):** горизонтальний або вертикальний список усіх фото й відео з `product_media`, перемикання по кліку та бейдж `Video` для відеороликів.
  - **Деталі:** повний опис, ціна, залишок і таблиця характеристик із `attributes` (`JSONB`).
- **`/seller` (Кабінет продавця):**
  - Таблиця власних товарів + форма створення/редагування товару.
  - **Мультизавантаження галереї (`multiple` / drag-and-drop):** вибір кількох фото й відео одночасно, прямий upload кожного файлу в S3 через Pre-signed URLs, позначення головного фото (`isMain`), зміна порядку (`sortOrder`) та видалення окремих файлів.

---

## 7. Критерії приймання та тестування
1. **Integration Tests (`catalog-service`):**
   - `GET /api/v1/catalog/products` доступний без токена (`200 OK`).
   - `BUYER` отримує `403 Forbidden` при спробі створити товар або запросити Pre-signed URL.
   - `SELLER` може створити товар, прив'язати медіа, оновити свій товар, але отримує `403 Forbidden` при спробі змінити чужий товар.
2. **API Gateway:** публічні `GET /api/v1/catalog/**` проходять без JWT; `POST/PATCH/DELETE` на `/api/v1/seller/**` вимагають валідний JWT.
3. **E2E в браузері:** продавець додає товар із фото на `/seller` → товар з'являється на вітрині `/` та відкривається на `/products/[id]`.
