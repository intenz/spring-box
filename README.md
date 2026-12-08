# Spring Box

A microservices e-commerce monorepo built with **Spring Boot 4**, **Spring Cloud Gateway**, **Next.js 15**, **PostgreSQL**, **Redis**, and **AWS** integrations (Cognito & S3).

## Architecture

Each backend service owns its own database (**Database-per-Service**) and is exposed through a single **API Gateway**:

| Component | Path | Port | Responsibility |
| --- | --- | --- | --- |
| API Gateway | `services/api-gateway/` | `8080` | Routing, JWT validation, Redis rate limiting, CORS |
| Auth Service | `services/auth-service/` | `8081` | Registration/login (AWS Cognito or local dev), user profiles, RBAC (`BUYER`, `SELLER`, `ADMIN`) |
| Catalog Service | `services/catalog-service/` | `8082` | Products, segments, categories, PostgreSQL FTS + `pg_trgm`, Redis caching, S3 pre-signed media URLs |
| Order Service | `services/order-service/` | `8083` | Redis shopping cart, checkout, atomic stock reservation, orders |
| Frontend | `frontend/` | `3000` | Next.js 15 + React 19 + Tailwind CSS + TanStack Query |

## Tech Stack

- **Backend:** Java 27, Spring Boot 4.2, Spring Cloud 2026, Spring Security (OAuth2 Resource Server / JWT), Flyway
- **Frontend:** Next.js 15, React 19, TypeScript, Tailwind CSS 4, TanStack Query
- **Data & Infra:** PostgreSQL 16 (3 isolated instances), Redis 7, Docker Compose
- **Cloud (optional):** AWS Cognito, AWS S3

## Getting Started

### Prerequisites

- Java 27+
- Node.js 22+
- Docker & Docker Compose

### 1. Environment Variables

Copy the example environment file and fill in your values (or leave AWS Cognito/S3 disabled for local development):

```bash
cp .env.example .env
```

> Never commit `.env` or any real credentials. `.env` is ignored by `.gitignore`.

### 2. Start Infrastructure

```bash
docker compose up -d
```

This starts:
- `auth-db` on `localhost:5432`
- `catalog-db` on `localhost:5433`
- `order-db` on `localhost:5434`
- `redis` on `localhost:6379`

### 3. Run Backend Services

Run each service from the repository root using the Maven wrapper:

```bash
./mvnw -pl services/api-gateway spring-boot:run
./mvnw -pl services/auth-service spring-boot:run
./mvnw -pl services/catalog-service spring-boot:run
./mvnw -pl services/order-service spring-boot:run
```

To run tests across all modules:

```bash
./mvnw test
```

### 4. Run Frontend

```bash
cd frontend
npm install
npm run dev
```

The frontend will be available at `http://localhost:3000`.

## Documentation

- [Roadmap](roadmap.md)
- [Specifications](specs/)
- [Learning Log](learn.md)

## License

This project is licensed under the [MIT License](LICENSE).
