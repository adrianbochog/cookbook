# cookbook-web

React + TypeScript SPA for the Cookbook (ReciMe) project.

## Tech stack

| Concern          | Library / Tool                        |
|------------------|---------------------------------------|
| UI framework     | React 18                              |
| Language         | TypeScript 5                          |
| Build tool       | Vite 5                                |
| Styling          | TailwindCSS 4 (via `@tailwindcss/vite`)|
| Data fetching    | TanStack Query (React Query v5)       |
| Routing          | React Router v6                       |
| Animations       | Framer Motion                         |
| Production server| Nginx (via Docker)                    |

---

## Running locally

**Prerequisites:** Node.js 20+, and the API running on `http://localhost:8080`  
(see the [root README](../README.md) for API setup options).

```bash
npm install
npm run dev
```

The app opens at **http://localhost:3000**.  
Vite automatically proxies `/api/*` requests to `http://localhost:8080` — no CORS configuration needed.

### Other scripts

| Command           | Description                            |
|-------------------|----------------------------------------|
| `npm run build`   | TypeScript check + Vite production build → `dist/` |
| `npm run preview` | Serve the production build locally     |

---

## Project structure

```
src/
├── api/
│   └── cookbookApi.ts        # Thin fetch wrapper for all API calls
├── components/
│   ├── Navbar.tsx
│   ├── PageTransition.tsx    # Framer Motion route wrapper
│   ├── Pagination.tsx
│   ├── RecipeCard.tsx
│   ├── RecipeCardSkeleton.tsx
│   └── SearchFilters.tsx     # Builds RSQL filter strings
├── hooks/
│   ├── useCreateRecipe.ts    # React Query mutation
│   ├── useDebounce.ts        # Debounce hook for search input
│   ├── useDeleteRecipe.ts
│   ├── useRecipe.ts          # Single recipe query
│   ├── useRecipes.ts         # Paginated recipe search query
│   └── useUpdateRecipe.ts
├── pages/
│   ├── RecipeDetailPage.tsx  # View a single recipe
│   ├── RecipeFormPage.tsx    # Create or edit a recipe
│   └── RecipeListPage.tsx    # Searchable, paginated recipe grid
├── types/
│   └── index.ts              # Shared TypeScript interfaces and types
├── App.tsx                   # Root component, routes, QueryClient
├── index.css                 # Tailwind base + global styles
└── main.tsx                  # React DOM entry point
```

---

## Key patterns

### Data fetching

All server state lives in React Query. Components never call `fetch` directly — they use the hooks in `src/hooks/`, which call the functions in `src/api/cookbookApi.ts`.

After any mutation (create, update, delete), the relevant query key is invalidated so the list and detail views refresh automatically.

### Search with RSQL

`SearchFilters` renders a dynamic list of filter rows (field + operator + value). Each change constructs an RSQL string (e.g. `title==*chicken*;dietaryTags=in=(VEGAN)`) and passes it to `useRecipes`. The filter is debounced (300 ms) before triggering a request.

### Routing

| Path                  | Component          |
|-----------------------|--------------------|
| `/`                   | Redirects → `/recipes` |
| `/recipes`            | `RecipeListPage`   |
| `/recipes/new`        | `RecipeFormPage`   |
| `/recipes/:id`        | `RecipeDetailPage` |
| `/recipes/:id/edit`   | `RecipeFormPage`   |

`RecipeFormPage` doubles as create and edit — it checks for an `:id` param to determine which mode to operate in.

### API proxy

In development, `vite.config.ts` proxies `/api` to `http://localhost:8080`:

```ts
proxy: {
  '/api': {
    target: 'http://localhost:8080',
    changeOrigin: true,
  },
},
```

In production (Docker), Nginx handles the same proxy from `cookbook-web` to `cookbook-api`:

```nginx
location /api {
    proxy_pass http://api:8080;
}
```

The frontend code uses only relative paths (`/api/recipes`), so no environment-specific base URL is needed.

---

## Docker build

The `Dockerfile` uses a two-stage build:

1. **Build stage** (`node:20-alpine`): installs dependencies and runs `npm run build` → outputs to `dist/`
2. **Runtime stage** (`nginx:alpine`): copies `dist/` and `nginx.conf` — no Node.js in the final image

```bash
# Build and run the image standalone (API must be accessible as "api" on port 8080)
docker build -t cookbook-web .
docker run -p 3000:80 cookbook-web
```

Use `docker compose up` from the repo root to wire everything together.
