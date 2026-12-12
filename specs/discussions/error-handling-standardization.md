# Discussion: Стандартизація обробки помилок та бізнес-ексепшенів

**Статус:** Released  
**Дата:** 12.12.2026  
**Пов'язані сервіси:** `auth-service`, `catalog-service`, `order-service`, `interaction-service`, `payment-service`, `frontend`

---

## 1. Контекст і виявлені прогалини
Під час аудиту обробки помилок у всіх 5 мікросервісах виявлено:
1. Уся бізнес-логіка кидає `ResponseStatusException` із англомовним текстом без машиночитаного `errorCode`.
2. У `auth-service` та `catalog-service` відсутній обробник `MethodArgumentNotValidException` (`@Valid`), а в `interaction-service` взагалі відсутній `GlobalExceptionHandler`.
3. Немає єдиного fallback-обробника для непередбачених `Exception`, а клієнт не отримує структурований `fieldErrors` для валідації форм.

---

## 2. Єдиний контракт помилок (Error Response Contract)
Усі 5 мікросервісів повертають уніфіковану структуру `ApiErrorResponse`:

```json
{
  "status": 409,
  "errorCode": "INSUFFICIENT_STOCK",
  "message": "Insufficient stock for product ...",
  "fieldErrors": {},
  "timestamp": "2026-12-12T11:30:00Z"
}
```

- `status` — HTTP-код статусу (`400`, `401`, `403`, `404`, `409`, `500`).
- `errorCode` — стабільний машиночитаний код (`VALIDATION_ERROR`, `INSUFFICIENT_STOCK`, `CART_EMPTY`, `ORDER_CANCELLED`, `PAYMENT_ALREADY_EXISTS`, `INTERNAL_ERROR` тощо).
- `message` — людиночитаний опис помилки (зворотна сумісність із існуючими інтеграційними тестами).
- `fieldErrors` — словник `field -> errorMessage` для помилок валідації (`MethodArgumentNotValidException`).
- `timestamp` — час виникнення помилки (UTC).

---

## 3. Архітектура в бекенді та фронтенді
1. **Не плодити десятки класів ексепшенів:**
   - У кожному сервісі в пакеті `config` додаються `ApiException(HttpStatus status, String errorCode, String message)` та `ApiErrorResponse`.
   - `GlobalExceptionHandler` у всіх 5 сервісах (`auth`, `catalog`, `order`, `interaction`, `payment`) уніфіковано обробляє:
     - `ApiException` → повертає точний `errorCode` та `status`.
     - `ResponseStatusException` → автоматично мапить HTTP-статус у базовий `errorCode` (`NOT_FOUND`, `CONFLICT`, `FORBIDDEN`, `UNAUTHORIZED`, `BAD_REQUEST`).
     - `MethodArgumentNotValidException` → `400`, `errorCode = "VALIDATION_ERROR"`, заповнений `fieldErrors`.
     - `Exception` → `500`, `errorCode = "INTERNAL_ERROR"` із логуванням на сервері без витоку стектрейсу.
2. **Ключові бізнес-помилки переводяться на `ApiException` із семантичними кодами:**
   - `catalog-service`: `INSUFFICIENT_STOCK`, `PRODUCT_NOT_FOUND`, `PRODUCT_ACCESS_DENIED`, `CATEGORY_NOT_FOUND`, `CATEGORY_CONFLICT`.
   - `order-service`: `CART_EMPTY`, `ORDER_NOT_FOUND`, `ORDER_ACCESS_DENIED`, `ORDER_CANNOT_CANCEL`, `ORDER_ALREADY_CANCELLED`.
   - `payment-service`: `PAYMENT_ALREADY_EXISTS`, `PAYMENT_NOT_FOUND`, `PAYMENT_ACCESS_DENIED`, `PAYMENT_INVALID_STATE`.
   - `auth-service`: `EMAIL_ALREADY_REGISTERED`, `INVALID_CREDENTIALS`, `MISSING_REFRESH_TOKEN`, `FORBIDDEN_ROLE`.
3. **Фронтенд (`frontend/src/lib/api.ts`):**
   - `ApiError` зберігає `status`, `errorCode` та `fieldErrors`.
   - Додається мапа локалізованих українських повідомлень за `errorCode`, щоб користувач бачив зрозуміле пояснення замість сирого англійського тексту.
