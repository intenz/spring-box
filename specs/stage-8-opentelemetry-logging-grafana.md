# Специфікація Етапу 8: OpenTelemetry, Структуроване Логування та Grafana Телеметрія

**Статус:** Released  
**Архітектура:** Повна наскрізна спостережуваність (Traces + Logs + Metrics) для всіх 6 мікросервісів  
**Пов'язані сервіси:** `api-gateway`, `auth-service`, `catalog-service`, `order-service`, `interaction-service`, `payment-service`, `compose.yaml`, `infra/grafana/`

---

## 1. Мета та поточний стан
На Етапі 5 у `compose.yaml` уже розгорнуто **Prometheus**, **Loki** та **Grafana**, а кожен сервіс експонує метрики через `micrometer-registry-prometheus`. Проте зараз:
- Немає **розподіленого трейсингу (OpenTelemetry)** — неможливо простежити один запит від `api-gateway` через `order-service` (Feign / LoadBalancer / Kafka / Temporal) до `catalog-service` чи `payment-service`.
- Логи не містять `traceId` / `spanId` у структурованому JSON-форматі та не доставляються централізовано в **Loki** з кореляцією до трейсів.
- У Grafana немає готових дашбордів для перегляду латентності, помилок (`errorCode`) і трейсів у реальному часі.

**Ціль Етапу 8:** підключити **OpenTelemetry + Grafana Tempo + Loki + Prometheus** так, щоб у Grafana можна було одразу бачити, що саме працює коректно, а на якому сервісі/запиті/SQL-виклику виникає збій чи затримка.

---

## 2. Цільовий стек телеметрії

| Сигнал | Інструмент у сервісах | Бекенд зберігання (`compose.yaml`) | Візуалізація |
| :--- | :--- | :--- | :--- |
| **Traces (Трейси)** | Micrometer Tracing + `opentelemetry-exporter-otlp` | **Grafana Tempo** (через OTLP `4317`/`4318`) | **Grafana** (Explore / Tempo) |
| **Logs (Логи)** | Structured JSON Logback (`traceId`, `spanId`, `service`) | **Grafana Loki** (`:3100`, доставка через Grafana Alloy / Promtail або Loki appender) | **Grafana** (Loki + перехід за `traceId` у Tempo) |
| **Metrics (Метрики)** | Spring Boot Actuator + `micrometer-registry-prometheus` | **Prometheus** (`:9090`, + exemplars з `traceId`) | **Grafana** (Provisioned Dashboards) |

---

## 3. План реалізації

### Крок 1. Інфраструктура (`compose.yaml` та `infra/`)
1. Додати сервіс **`tempo`** (`grafana/tempo`) з увімкненим OTLP receiver (`4317` gRPC, `4318` HTTP).
2. Налаштувати збір логів у **`loki`** (через **Grafana Alloy** / **Promtail** або прямий Logback Loki appender для локальних процесів).
3. Оновити `infra/grafana/provisioning/datasources/datasources.yaml`:
   - Додати datasource **Tempo** з `tracesToLogsV2` (прив'язка до **Loki** по `traceId`) та `tracesToMetrics` (прив'язка до **Prometheus**).
   - У **Loki** додати `derivedFields` для автоматичного клікабельного переходу з `traceId` у логах прямо в трейс у **Tempo**.
4. Додати `infra/grafana/provisioning/dashboards/` із готовим JSON-дашбордом **Spring Box Overview** (RPS, p95/p99 latency, 4xx/5xx error rate, JVM heap, DB Hikari pool, Kafka/Feign виклики).

### Крок 2. OpenTelemetry у всіх 6 Java-сервісах
1. У батьківський `pom.xml` / сервіси додати:
   - `org.springframework.boot:spring-boot-starter-actuator`
   - `io.micrometer:micrometer-tracing-bridge-otel`
   - `io.opentelemetry:opentelemetry-exporter-otlp`
   - Для OpenFeign в `order-service`: `io.github.openfeign:feign-micrometer`, щоб W3C `traceparent` автоматично прокидався в `catalog-service` на обидва порти (`8082`/`8092`).
   - Для Kafka (`order-service`, `interaction-service`, `payment-service`): увімкнути `spring.kafka.template.observation-enabled=true` та `spring.kafka.listener.observation-enabled=true` для передачі `traceparent` через заголовки Kafka-повідомлень.
2. У `application.yaml` кожного сервісу налаштувати:
   - `management.tracing.sampling.probability: 1.0` (для dev/тестування 100% запитів).
   - `management.otlp.tracing.endpoint: ${OTEL_EXPORTER_OTLP_ENDPOINT:http://localhost:4318/v1/traces}`.
   - `logging.pattern.level: "%5p [${spring.application.name:},%X{traceId:-},%X{spanId:-}]"` (або JSON-енкодер Logback).

### Крок 3. Контекстні логи та бізнес-помилки
1. У `GlobalExceptionHandler` усіх 5 сервісів логувати `errorCode`, HTTP `status` та `traceId` для 4xx/5xx помилок (без шуму стектрейсів на очікувані 4xx і з повним стектрейсом на 500).
2. Переконатися, що кожен сервіс пише структуровані логи (JSON або єдиний формат із `service`, `traceId`, `spanId`, `level`, `message`).

---

## 4. Критерії приймання
1. Один запит від `api-gateway` → `order-service` → `catalog-service` (через Feign) відображається в **Grafana Tempo** як єдине дерево спанів з точним часом кожного кроку.
2. Асинхронний ланцюжок `order-service` → Kafka → `interaction-service` зберігає той самий `traceId`.
3. У **Grafana Loki** видно логи всіх сервісів, а клік по `traceId` у лозі одразу відкриває відповідний трейс у **Tempo**.
4. У **Grafana** відкривається готовий дашборд **Spring Box Overview** із реальними метриками, помилками та затримками.
