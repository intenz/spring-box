# Discussion: Налаштування OpenFeign та Spring Cloud LoadBalancer на кількох портах

**Статус:** Released (налаштовано, готово до багатопортового запуску з профілем `lb-test`)  
**Дата:** 13.12.2026  
**Пов'язані сервіси:** `order-service`, `catalog-service`

---

## 1. Мета та альтернативи балансування
Перевірити на практиці client-side балансування навантаження між кількома інстансами одного мікросервісу (на різних портах) за допомогою **Spring Cloud OpenFeign** та **Spring Cloud LoadBalancer** (без підняття окремого Eureka/Consul-сервера).

### Коротке порівняння підходів у Spring Boot / Cloud:
1. **Netflix Ribbon (застарілий):** раніше був стандартом client-side балансування у Spring Cloud, але наразі перебуває в maintenance/deprecated статусі та вилучений із сучасних версій Spring Cloud.
2. **Spring Cloud LoadBalancer (актуальний у коді):** легка заміна Ribbon з підтримкою Round-Robin та Random, яка безпосередньо інтегрується з `@LoadBalanced` `RestClient`/`WebClient` і OpenFeign. Зручний для локального тестування кількох портів або коли немає зовнішнього балансувальника.
3. **Інфраструктурне балансування (продакшн-стандарт):** у Kubernetes (Service / Service Mesh) та на AWS (Application Load Balancer, ECS Service Connect) маршрутизація та балансування виносяться на рівень інфраструктури, тому client-side балансування в Java-коді зазвичай не потрібне. Рішення щодо фінальної схеми для AWS буде прийнято на Етапі 7.

---

## 2. Який сервіс найкраще обрати
Рекомендована зв'язка: **`order-service` → `catalog-service`**.

### Чому саме `catalog-service`:
1. **Найбільше навантаження в системі:** саме `catalog-service` обслуговує пошук, перегляд товарів та критичні перевірки залишків/цін при роботі з кошиком і чекаутом, тому в реальному продакшені він першим масштабується горизонтально (2+ інстанси).
2. **Готовий синхронний клієнт:** в `order-service` уже існує `CatalogClient` (`getProduct`, `reserveStock`, `releaseStock`), який зараз використовує `RestClient` із фіксованим `CATALOG_SERVICE_URL`. Заміна або дублювання його через `@FeignClient` покаже роботу балансувальника на реальному бізнес-сценарії, а не на штучному «hello-world».
3. **Стейтлес-природа:** `catalog-service` зберігає дані у PostgreSQL та спільному Redis, тому два його інстанси на різних портах (`8082` і `8092`) працюють узгоджено без розсинхрону стану.

---

## 3. Архітектура тестового стенду

```text
order-service (8083)
  └── @FeignClient(name = "catalog-service")
        └── Spring Cloud LoadBalancer (Round-Robin)
              ├── http://localhost:8082  (catalog-service #1)
              └── http://localhost:8092  (catalog-service #2)
```

---

## 4. План налаштування

### Крок 1. Залежності (`services/order-service/pom.xml`)
У кореневому `pom.xml` уже підключено `spring-cloud-dependencies` (`2026.0.0`), тому в `order-service` достатньо додати:
- `org.springframework.cloud:spring-cloud-starter-openfeign`
- `org.springframework.cloud:spring-cloud-starter-loadbalancer`

### Крок 2. Індикація порту інстансу (`catalog-service`)
Додати легкий фільтр або заголовок відповіді `X-Instance-Port` (значення з `server.port`) та логування порту при обробці запиту, щоб під час тесту було видно, який саме інстанс відповів.

### Крок 3. Конфігурація інстансів (`order-service/src/main/resources/application.yaml`)
Використати вбудований `SimpleDiscoveryClient` для статичного списку інстансів (під окремим профілем або дефолтно для локального тесту):

```yaml
spring:
  cloud:
    discovery:
      client:
        simple:
          instances:
            catalog-service:
              - uri: http://localhost:8082
              - uri: http://localhost:8092
```

### Крок 4. Feign-клієнт (`order-service`)
1. Увімкнути `@EnableFeignClients` на `OrderServiceApplication`.
2. Оголосити інтерфейс:
   ```java
   @FeignClient(name = "catalog-service")
   public interface CatalogFeignClient {
       @GetMapping("/api/v1/catalog/products/{id}")
       CatalogProduct getProduct(@PathVariable("id") UUID id);
       ...
   }
   ```
3. Підключити його в `CartService` / `OrderService` (замість прямого `RestClient` або за feature-прапорцем).

---

## 5. План перевірки наживо
1. Запустити два інстанси `catalog-service`: на порту `8082` та з `SERVER_PORT=8092`.
2. Запустити `order-service` (`8083`) і виконати серію запитів (наприклад, додавання в кошик / перегляд кошика / оформлення замовлення).
3. Перевірити в логах обох інстансів `catalog-service` та по заголовку `X-Instance-Port`, що запити рівномірно чергуються `8082 → 8092 → 8082 → 8092` (Round-Robin).
4. Зупинити один із інстансів і перевірити поведінку клієнта при частковій недоступності (та за потреби додати retry/health-check).
