# Специфікація Етапу 7: Продакшн-деплой на AWS та CI/CD

**Статус:** Released *(Dockerfiles, GitHub Actions CI/CD, Terraform AWS IaC з безкоштовним доменом `*.cloudfront.net`, `COOKIE_SECURE` та CORS реалізовано)*  
**Архітектура:** Контейнеризовані мікросервіси (`services/*` + `frontend`) у хмарі AWS  
**Мета:** Підготувати монорепозиторій **Spring Box** до безпечного, відтворюваного продакшн-деплою на AWS із CI/CD, HTTPS, керованими базами даних і моніторингом.

---

## 1. Цільова AWS-інфраструктура
| Компонент | Локально (`compose.yaml`) | У продакшн (AWS) |
| :--- | :--- | :--- |
| **Вхід і маршрутизація** | `api-gateway :8080` | **CloudFront (`https://*.cloudfront.net` — безкоштовний HTTPS домен AWS)** → **AWS ALB** → **API Gateway** / **Frontend** |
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

## 2. Контейнеризація (`Dockerfile` + multi-stage builds) — *Виконано*
1. **Java-сервіси (`services/Dockerfile` + `.dockerignore`):**
   - Multi-stage `Dockerfile`: Maven/JDK 27 build (`ARG SERVICE_NAME`) → легкий `eclipse-temurin:27-jre-alpine` runtime.
   - Не-root користувач `spring`, JVM memory limits (`-XX:MaxRAMPercentage=75.0`).
2. **Frontend (`frontend/Dockerfile` + `next.config.ts`):**
   - Multi-stage `Dockerfile` (`next build` у `output: "standalone"` режимі) → мінімальний Node 22 Alpine образ із не-root користувачем `nextjs`.

---

## 3. Infrastructure as Code (IaC) & Безпека — *Виконано*
- **Terraform у `infra/terraform/` (`versions.tf`, `variables.tf`, `network.tf`, `security.tf`, `data.tf`, `ecs_cloudfront.tf`, `outputs.tf`):**
  - VPC (public subnets для ALB, private subnets для ECS/RDS/ElastiCache).
  - Security Groups за принципом найменших привілеїв (ALB відкритий на `80`, до ECS/RDS/Redis доступ лише всередині VPC).
  - IAM Task Roles для `catalog-service` (доступ до S3 `amzn-s3-box-spring` без статичних ключів).
  - **Безкоштовний HTTPS домен від AWS:** **CloudFront Distribution** перед ALB видає готовий безкоштовний домен `https://<id>.cloudfront.net` (output `free_https_url`) з TLS без купівлі власного домену.
- **Cookies & CORS у продакшн:**
  - `auth-service` (`AuthController`): параметр `app.cookie.secure` (`COOKIE_SECURE`, дефолт `false`, у HTTPS/prod — `true`) керує прапорцем `Secure` на `HttpOnly` cookies.
  - `api-gateway` (`SecurityConfig`): параметр `app.cors.allowed-origins` (`CORS_ALLOWED_ORIGINS`) підтримує патерни включно з `https://*.cloudfront.net`.

---

## 4. CI/CD Pipeline (GitHub Actions) — *Виконано*
- **`.github/workflows/ci.yml` (PR / Push на `main`):**
  1. Запуск `mvn -B test` (усі 6 Java-модулів).
  2. `npm ci`, `npx tsc --noEmit` та `npm run build` у `frontend/`.
- **`.github/workflows/deploy.yml` (`push` на `main` → `dev`, або ручний запуск `workflow_dispatch` для `dev` / `stage` / `prod`):**
  1. Збірка Docker-образів усіх 6 сервісів і `frontend` та пуш у **GitHub Container Registry (`ghcr.io`)** з тегами `<env>-<sha>` та `<env>-latest`.
  2. Деплой у відповідний GitHub Environment (`dev`, `stage`, `prod`) через налаштовані секрети середовища (`DEPLOY_WEBHOOK_URL` / `DEPLOY_TOKEN` або подальший крок ECS).

---

## 5. Критерії приймання
1. Усі Docker-образи збираються локально без помилок (`docker compose build`).
2. Terraform-план (`terraform validate` / `terraform plan`) валідний.
3. CI-пайплайн у `.github/workflows/ci.yml` зеленим проганяє тести, білд і лінтинг на кожен push.
4. Після деплою в AWS усі `/actuator/health` відповідають `UP`, S3 + Cognito працюють через IAM Roles, а метрики збираються в Prometheus/Grafana.
