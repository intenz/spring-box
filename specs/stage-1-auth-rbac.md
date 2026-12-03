# Специфікація Етапу 1: API Gateway, Auth Service (AWS Cognito), RBAC та React Frontend

**Статус:** In Progress  
**Архітектура:** Мікросервісна (`services/api-gateway` + `services/auth-service` + `frontend`)  
**Фактичний час реалізації (під ключ, 03.12.2026):**
- Локальна авторизація + API Gateway + Auth Service (RBAC, Flyway, PostgreSQL) + Next.js + TanStack Query + тести: **~55 хв** (16:46–17:41)
- Інтеграція реального AWS Cognito (`SECRET_HASH`, `/confirm`, мапінг помилок, тестування та відладка): **~1 год 40 хв** (17:28–18:50)
- **Разом:** **~2 год 35 хв** (з урахуванням налаштування User Pool, `SECRET_HASH`, `@Profile("!cognito")` та тестування)

---

## 1. Мета етапу
Винести автентифікацію та управління користувачами в окремий мікросервіс `auth-service` за **API Gateway**:
- **API Gateway (`services/api-gateway/`, порт `8080`):** єдина точка входу для фронтенду, перевірка JWT від AWS Cognito, rate limiting, маршрутизація запитів до мікросервісів.
- **Auth Service (`services/auth-service/`, порт `8081`):** окремий сервіс зі своєю БД PostgreSQL (`auth_db` + Flyway), відповідає за реєстрацію/логін (через AWS Cognito), синхронізацію профілів та RBAC (`BUYER`, `SELLER`, `ADMIN`).
- **Frontend (`frontend/`, порт `5173`):** React SPA, що спілкується виключно з API Gateway (`http://localhost:8080`).

---

## 2. Потік запитів (Request Flow)
```text
[React SPA] ---> [API Gateway :8080] ---> [Auth Service :8081] ---> [PostgreSQL auth_db]
                       |                           |
                 (Перевірка JWT)             (AWS Cognito)
```
1. Публічні маршрути (`/api/v1/auth/register`, `/api/v1/auth/confirm`, `/api/v1/auth/login`, `/api/v1/health`) проходять через Gateway без JWT до `auth-service`.
2. Захищені маршрути (`/api/v1/users/**`, `/api/v1/admin/**`, а далі `/api/v1/catalog/**`, `/api/v1/orders/**`) перевіряються на **API Gateway** (валідація підпису JWT через JWKS від AWS Cognito).
3. Gateway додає заголовки контексту (`X-User-Sub`, `X-User-Email`, `X-User-Roles`) або прокидає JWT до внутрішнього сервісу, а `auth-service` застосовує бізнес-RBAC.

---

## 3. Схема бази даних `auth_db` (`services/auth-service`)

Міграція `src/main/resources/db/migration/V1__init_users_rbac.sql`:

```sql
CREATE TABLE users (
    id          UUID PRIMARY KEY,
    cognito_sub VARCHAR(128) NOT NULL UNIQUE,
    email       VARCHAR(255) NOT NULL UNIQUE,
    full_name   VARCHAR(255),
    role        VARCHAR(32)  NOT NULL CHECK (role IN ('BUYER', 'SELLER', 'ADMIN')),
    status      VARCHAR(32)  NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'BLOCKED')),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_users_role ON users(role);
```

---

## 4. API Контракти (через API Gateway `:8080`)

### Публічні Auth-ендпоінти (`/api/v1/auth/**` → `auth-service`)
| Метод | Шлях | Доступ | Опис |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/auth/register` | Public | Реєстрація в AWS Cognito + створення профілю в `auth_db` |
| `POST` | `/api/v1/auth/confirm` | Public | Підтвердження email кодом з Cognito |
| `POST` | `/api/v1/auth/login` | Public | Логін через Cognito, повертає `accessToken`, `idToken`, `refreshToken` |
| `POST` | `/api/v1/auth/refresh` | Public | Оновлення `accessToken` за `refreshToken` |
| `POST` | `/api/v1/auth/forgot-password` | Public | Надсилання коду скидання пароля на email |
| `POST` | `/api/v1/auth/reset-password` | Public | Підтвердження коду та встановлення нового пароля |

### Захищені Users / RBAC-ендпоінти (`auth-service`)
| Метод | Шлях | Доступ | Опис |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/users/me` | Authenticated | Профіль поточного користувача (JIT-створення за `cognito_sub`) |
| `PATCH` | `/api/v1/users/me` | Authenticated | Оновлення `fullName` |
| `GET` | `/api/v1/admin/users` | `ADMIN` | Список користувачів (пагінація) |
| `PATCH` | `/api/v1/admin/users/{id}/role` | `ADMIN` | Зміна ролі (`BUYER` / `SELLER` / `ADMIN`) у БД та Cognito |

---

## 5. Frontend (`frontend/`)
- **Стек:** Next.js 15 + React 19 + TypeScript + Tailwind CSS + **TanStack Query (`@tanstack/react-query`)**.
- **Взаємодія:** усі запити йдуть через типізований клієнт `src/lib/api.ts` (`authApi`, `usersApi`, `sellerApi`, `adminApi`) на `NEXT_PUBLIC_API_BASE_URL=http://localhost:8080/api/v1` (API Gateway), а стани `isLoading`, `error`, кешування та інвалідація керуються через `useQuery` / `useMutation` (`QueryProvider` у `app/layout.tsx`) без ручних `try/catch` у компонентах.
- **Сторінки:** `/`, `/register`, `/confirm`, `/login`, `/forgot-password`, `/profile`, `/seller` (захищена `SELLER`/`ADMIN`), `/admin` (захищена `ADMIN`).

---

## 6. Критерії приймання та тестування
1. **API Gateway:** запит без токена на `/api/v1/users/me` блокується на рівні Gateway (`401 Unauthorized`).
2. **Auth Service (Testcontainers + PostgreSQL):**
   - `POST /api/v1/auth/register` і `login` коректно взаємодіють з Cognito (замоканим у тестах, реальним у dev).
   - `BUYER` отримує `403 Forbidden` на `/api/v1/admin/users`.
   - `ADMIN` отримує `200 OK` на `/api/v1/admin/users` та може змінити роль.
3. **E2E:** реєстрація в React → підтвердження email → логін → запит `/api/v1/users/me` через API Gateway.
