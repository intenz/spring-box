# Специфікація Етапу 9: Повне тестування перед білдом, E2E на кожну сторінку та Git Hooks

**Статус:** Released  
**Дата:** 20.12.2026  
**Пов'язані модулі:** `services/*`, `frontend/`, `.github/workflows/`, `.githooks/`

---

## 1. Мета
Забезпечити обов'язковий прогін усіх тестів (backend + frontend + E2E) **перед** кожним комітом/пушем локально та **перед** кожним білдом/деплоєм у GitHub Actions:
1. Жоден Docker-образ не збирається і не деплоїться на `dev`/`stage`/`prod`, поки не пройдуть усі тести.
2. Кожна з **13 сторінок** Next.js фронтенду має автоматичний End-to-End (Playwright) тест.
3. Локальні git-хуки `pre-commit` і `pre-push` блокують коміт/пуш при поломці компіляції чи тестів.

---

## 2. Покриття E2E тестами всіх 13 сторінок (`frontend/e2e/pages.spec.ts`)
| № | Маршрут | Перевірка в Playwright |
| :--- | :--- | :--- |
| 1 | `/` | Вітрина каталогу, пошук, фільтри, навігація |
| 2 | `/products/[id]` | Детальна картка товару, ціна, наявність, кнопка додавання в кошик |
| 3 | `/cart` | Кошик покупця, підсумок, перехід до оформлення |
| 4 | `/checkout` | Форма оформлення замовлення, валідація полів |
| 5 | `/orders` | Список замовлень покупця, статуси |
| 6 | `/payments/[orderId]` | Сторінка оплати замовлення, кнопки підтвердження/відхилення |
| 7 | `/login` | Форма входу (email + password) |
| 8 | `/register` | Форма реєстрації з вибором ролі |
| 9 | `/confirm` | Підтвердження email-кодом |
| 10 | `/forgot-password` | Запит на скидання пароля |
| 11 | `/profile` | Профіль користувача |
| 12 | `/seller` | Кабінет продавця (товари, замовлення, пропозиція категорії) |
| 13 | `/admin` | Адмін-панель (користувачі, модерація категорій) |

---

## 3. GitHub Actions Gate (`.github/workflows/ci.yml` та `deploy.yml`)
- **`ci.yml` (PR / Push на `main`):**
  1. `backend-test`: `mvn -B test` по всіх 6 сервісах.
  2. `frontend-check`: `npm ci`, `npx tsc --noEmit`, `npm run build`.
  3. `e2e-test`: Playwright Chromium по всіх 13 сторінках.
- **`deploy.yml` (Push на `main` → `dev`, `workflow_dispatch` → `dev` / `stage` / `prod`):**
  1. Обов'язковий job `verify` (`mvn -B test` + `tsc` + `next build` + Playwright E2E) **перед** збіркою Docker-образів.
  2. `build-java-images` та `build-frontend-image` (`needs: [resolve-target, verify]`) → пуш у `ghcr.io`.
  3. `deploy` (`needs: [resolve-target, build-java-images, build-frontend-image]`).

---

## 4. Локальні Git Hooks (`.githooks/`)
- **`.githooks/pre-commit`:** швидка перевірка перед комітом — `tsc --noEmit` (фронтенд) + `mvn -o test-compile` (бекенд).
- **`.githooks/pre-push`:** повний прогін перед пушем — `mvn -o test` по всіх 6 сервісах + Playwright E2E тести по всіх 13 сторінках.
- Активація в репозиторії: `git config core.hooksPath .githooks`.
