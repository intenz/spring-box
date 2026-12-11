# Специфікація Етапу 7: Продакшн-деплой на AWS та CI/CD

**Статус:** Pending Release *(тільки план, без реалізації)*  
**Архітектура:** Контейнеризовані мікросервіси (`services/*` + `frontend`) у хмарі AWS  
**Мета:** Підготувати монорепозиторій **Spring Box** до безпечного, відтворюваного продакшн-деплою на AWS із CI/CD, HTTPS, керованими базами даних і моніторингом.

---

## 1. Цільова AWS-інфраструктура
| Компонент | Локально (`compose.yaml`) | У продакшн (AWS) |
| :--- | :--- | :--- |
| **Вхід і маршрутизація** | `api-gateway :8080` | **AWS ALB** (HTTPS / ACM TLS) → **API Gateway** |
| **Compute (Мікросервіси + Next.js)** | Локальні процеси / Docker | **AWS ECS (Fargate)** або **EKS** (окремі сервіси з auto-scaling) |
| **PostgreSQL** (`auth_db`, `catalog_db`, `order_db`, `payment_db`) | PostgreSQL 16 | **Amazon RDS for PostgreSQL** (Multi-AZ або окремі логічні БД/інстанси) |
| **Redis** | `redis:7-alpine` | **Amazon ElastiCache (Redis)** |
| **Apache Kafka** | `apache/kafka` (KRaft) | **Amazon MSK** (Managed Streaming for Apache Kafka) |
| **Cassandra** | `cassandra:4.1` | **Amazon Keyspaces** (або EC2/EKS StatefulSet) |
| **Temporal** | `temporalio/temporal` | **Temporal Cloud** або ECS-сервіс із RDS backend |
| **Медіа та CDN** | S3 `amzn-s3-box-spring` | **Amazon S3** + **Amazon CloudFront** |
| **Автентифікація** | AWS Cognito (`eu-north-1`) | **Amazon Cognito** (production User Pool + HTTPS callback URLs) |
| **Секрети та доступи** | `.env` / AWS CLI | **IAM Roles (Task Role)** + **AWS Secrets Manager / SSM** |

---

## 2. Контейнеризація (`Dockerfile` + multi-stage builds)
1. **Java-сервіси (`api-gateway`, `auth-service`, `catalog-service`, `order-service`, `interaction-service`, `payment-service`):**
   - Multi-stage `Dockerfile`: Maven/JDK 27 build → легкий `eclipse-temurin:27-jre-alpine` runtime.
   - Не-root користувач, `HEALTHCHECK` на `/actuator/health`, налаштовані JVM memory limits (`-XX:MaxRAMPercentage=75.0`).
2. **Frontend (`frontend/`):**
   - Multi-stage `Dockerfile` (`next build` у `output: "standalone"` режимі) → мінімальний Node 22 Alpine образ.

---

## 3. Infrastructure as Code (IaC) & Безпека
- **Terraform (або AWS CDK) у `infra/terraform/`:**
  - VPC (public subnets для ALB, private subnets для ECS/RDS/ElastiCache/MSK).
  - Security Groups за принципом найменших привілеїв (тільки ALB відкритий у світ по `443`).
  - IAM Task Roles для `catalog-service` (доступ до S3 без статичних ключів!).
- **Cookies & CORS у продакшн:**
  - `HttpOnly`, **`Secure=true`**, `SameSite=Lax` (або `None` при різних доменах), HTTPS через **ACM**.

---

## 4. CI/CD Pipeline (GitHub Actions)
- **PR / Push на `main`:**
  1. Запуск `./mvnw test` (усі 6 Java-модулів) + `npm run lint` / `tsc --noEmit` / `next build`.
  2. Збірка Docker-образів та пуш в **Amazon ECR**.
  3. Оновлення Task Definitions та rolling deploy в **ECS** (або Terraform apply).

---

## 5. Критерії приймання
1. Усі Docker-образи збираються локально без помилок (`docker compose build`).
2. Terraform-план (`terraform validate` / `terraform plan`) валідний.
3. CI-пайплайн у `.github/workflows/ci.yml` зеленим проганяє тести, білд і лінтинг на кожен push.
4. Після деплою в AWS усі `/actuator/health` відповідають `UP`, S3 + Cognito працюють через IAM Roles, а метрики збираються в Prometheus/Grafana.
