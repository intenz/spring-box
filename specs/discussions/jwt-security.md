# Discussion: Зберігання JWT — перехід із `localStorage` на `HttpOnly` Cookies

**Статус:** Released  
**Дата:** 05.12.2026  
**Пов'язані сервіси:** `auth-service`, `api-gateway`, `frontend`

---

## 1. Контекст і початкове рішення (`localStorage`)
На Етапі 1 для швидкого старту авторизації було реалізовано збереження `accessToken` та `refreshToken` у `localStorage` браузера на стороні Next.js (`frontend/src/lib/api.ts`). При кожному запиті фронтенд діставав токен з `localStorage` і додавав заголовок `Authorization: Bearer <token>`.

## 2. Виявлені проблеми під час рев'ю та тестування
1. **Вразливість до XSS:** будь-який JS-скрипт на сторінці має прямий доступ до `localStorage` і може викрасти JWT.
2. **Управління сесією на фронтенді:** життєвим циклом токена (запис, видалення, прострочені токени на публічних маршрутах) змушений керувати клієнтський код замість бекенду.

## 3. Прийняте рішення (`HttpOnly` Cookies під контролем бекенду)
Повністю прибрати зберігання токенів із `localStorage` та передати управління сесією **тільки бекенду**:
- **`auth-service` (`POST /api/v1/auth/login`, `/refresh`, `/logout`):**
  - Встановлює `springbox_access_token` (`HttpOnly; Path=/; SameSite=Lax; Max-Age=<expiresIn>`) та `springbox_refresh_token` (`HttpOnly; Path=/api/v1/auth; SameSite=Lax`) через заголовок `Set-Cookie`.
  - При `/logout` обнуляє обидві cookie (`Max-Age=0`).
- **`api-gateway`:**
  - Читає JWT з `HttpOnly` cookie `springbox_access_token` (або з `Authorization: Bearer ...` для curl/API-клієнтів).
  - Валідує підпис JWT (через AWS Cognito JWKS або локальний HS256 у dev-режимі) та прокидає заголовок `Authorization: Bearer <token>` до внутрішніх мікросервісів (`auth-service`, `catalog-service`).
- **`frontend/` (Next.js):**
  - Не має жодного доступу до JWT у JS; усі запити в `apiFetch` використовують `credentials: "include"`.
  - Вихід із системи викликає `POST /api/v1/auth/logout`.
