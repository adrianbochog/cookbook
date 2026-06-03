# Cookbook (ReciMe)

A full-stack recipe management app — Spring Boot REST API + React SPA + PostgreSQL.

## Stack

| Layer    | Technology                                      |
|----------|-------------------------------------------------|
| Backend  | Java 17, Spring Boot 3.5, Spring Data JPA       |
| Database | PostgreSQL 14, Liquibase migrations             |
| Search   | RSQL query language via `rsql-jpa-specification`|
| Frontend | React 18, TypeScript, Vite, TailwindCSS 4       |
| State    | TanStack Query (React Query v5)                 |
| Routing  | React Router v6                                 |
| Serving  | Nginx (production), Vite dev server (local)     |

---

## Running locally

### Option A — Docker Compose (recommended)

**Prerequisites:** Docker Desktop (or Docker Engine + Compose plugin)

```bash
# From the repo root
docker compose up --build
```

| Service  | URL                                     |
|----------|-----------------------------------------|
| Web UI   | http://localhost:3000                   |
| REST API | http://localhost:8080                   |
| Swagger  | http://localhost:8080/swagger-ui.html   |
| Database | localhost:5432  (db: `recime`, user: `postgres`, pass: `postgres`) |

Tear down and remove the database volume:

```bash
docker compose down -v
```

---

### Option B — Manual setup

#### 1. Database

Install PostgreSQL 14+ locally, then create the database:

```sql
CREATE DATABASE recime;
```

Liquibase runs automatically on first API startup and applies `db.changelog.sql`, so no manual schema creation is needed.

#### 2. Backend (cookbook-api)

**Prerequisites:** Java 17+, Maven 3.8+

```bash
cd cookbook-api

# (optional) override credentials if yours differ from the defaults
export DB_USERNAME=postgres
export DB_PASSWORD=postgres
# SPRING_DATASOURCE_URL defaults to jdbc:postgresql://localhost:5432/recime

mvn spring-boot:run
```

The API starts on **http://localhost:8080**.  
Swagger UI: **http://localhost:8080/swagger-ui.html**

#### 3. Frontend (cookbook-web)

**Prerequisites:** Node.js 20+

```bash
cd cookbook-web
npm install
npm run dev
```

The dev server starts on **http://localhost:3000** and proxies `/api` requests to `http://localhost:8080` (configured in `vite.config.ts`).

---

## Running tests

### Unit tests

```bash
cd cookbook-api
mvn test
```

### Integration tests

Integration tests use Testcontainers (requires Docker) and run against a real PostgreSQL container.

```bash
cd cookbook-api
mvn verify
```

Both unit tests (`*Test`) and integration tests (`*IntegrationTest`) run during `mvn verify`. Unit tests alone run with `mvn test`.

---

## Project structure

```
cookbook/
├── docker-compose.yml          # Orchestrates db, api, web
├── cookbook-api/               # Spring Boot REST API
│   ├── src/main/java/com/recime/recipes/
│   │   ├── config/             # CORS, OpenAPI, RSQL config
│   │   ├── controller/         # RecipeController
│   │   ├── domain/             # JPA entities (Recipe, Ingredient, …)
│   │   ├── dto/                # Request/response DTOs
│   │   ├── exception/          # Global exception handler + custom exceptions
│   │   ├── mapper/             # MapStruct mapper (Recipe ↔ DTO)
│   │   ├── repository/         # Spring Data JPA repositories
│   │   └── service/            # RecipeService + RecipeServiceImpl
│   └── src/main/resources/
│       ├── application.yml
│       └── db/changelog/db.changelog.sql   # Liquibase SQL changelog
└── cookbook-web/               # React + TypeScript SPA
    └── src/
        ├── api/                # Fetch wrapper (cookbookApi.ts)
        ├── components/         # Navbar, RecipeCard, SearchFilters, Pagination, …
        ├── hooks/              # React Query hooks (useRecipes, useCreateRecipe, …)
        ├── pages/              # RecipeListPage, RecipeDetailPage, RecipeFormPage
        └── types/              # Shared TypeScript interfaces
```

---

## Environment variables

### API

| Variable               | Default                                  | Description                |
|------------------------|------------------------------------------|----------------------------|
| `DB_USERNAME`          | `postgres`                               | PostgreSQL username         |
| `DB_PASSWORD`          | `postgres`                               | PostgreSQL password         |
| `SPRING_DATASOURCE_URL`| `jdbc:postgresql://localhost:5432/recime`| JDBC connection URL         |

### Web (Docker only)

The Nginx config proxies `/api` to `http://api:8080` (Docker service name). In local dev, Vite's proxy handles this automatically.

---

## Documentation

| Document | Description |
|---|---|
| [API Guide](./docs/API_GUIDE.md) | Complete REST API reference — all endpoints, request/response shapes, RSQL search, pagination, error codes, and `curl` examples |
| [Assumptions](./ASSUMPTIONS.md) | Design decisions and trade-offs — domain model, ingredient catalog, search strategy, DTO layer, and macro extensibility |
| [Frontend README](./cookbook-web/README.md) | Frontend-specific setup, project structure, routing table, and proxy configuration |

### Architecture diagrams

| Diagram | Description |
|---|---|
| [System architecture](./docs/architecture.mermaid) | Docker Compose network topology and local dev setup |
| [Database ERD](./docs/erd.mermaid) | Entity-relationship diagram (recipes, ingredients, join tables) |
| [API request flow](./docs/api-flow.mermaid) | Sequence diagram for create/update — ingredient resolution and persistence |
| [Search flow](./docs/search-flow.mermaid) | Sequence diagram for RSQL search from UI filter to DB query |
| [Frontend components](./docs/frontend-components.mermaid) | Component tree with hooks and API layer |
