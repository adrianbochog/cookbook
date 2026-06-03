# Design Decisions & Assumptions

This document records the key architectural and design choices made across the Cookbook project (API + frontend) and the reasoning behind each one.

---

## Domain Design

This section covers how the core business concepts — recipes, ingredients, dietary classification — are modelled as Java entities, how they relate to each other, and the trade-offs baked into each choice.

### Aggregate structure

The domain has one aggregate root: `Recipe`. It directly owns `RecipeIngredient` (the join entity) via a `CascadeType.ALL + orphanRemoval = true` one-to-many. `Ingredient` sits outside the aggregate as a shared catalog entity.

```
Recipe (aggregate root)
  ├── Set<DietaryTag>          @ElementCollection — owned, embedded in recipe_dietary_tags
  └── List<RecipeIngredient>   @OneToMany(cascade=ALL, orphanRemoval=true) — owned
            └── Ingredient     @ManyToOne(fetch=LAZY) — referenced, NOT owned
```

This boundary reflects actual ownership: when a recipe is deleted, its dietary tags and its ingredient *lines* (quantity, unit, the association itself) should be deleted too. But the `Ingredient` catalog row — "garlic" — should survive because other recipes may still reference it. `CASCADE` and `orphanRemoval` flow only through the ownership relationship, so this happens automatically without extra logic in the service.

**Pro:** Deletion is clean. `recipeRepository.delete(recipe)` cascades to `RecipeIngredient` rows and `recipe_dietary_tags` rows via the database `ON DELETE CASCADE` constraint and JPA's `orphanRemoval`. No manual cleanup needed for those.

**Con:** The `Ingredient` catalog is deliberately outside the cascade boundary, so orphaned ingredients (those no longer referenced by any recipe) require an explicit cleanup query (`ingredientRepository.deleteOrphaned()`). This must be called manually after every update and delete — it is easy to forget when adding new write paths.

---

### Recipe entity

`Recipe` holds the stable, recipe-level data: `title`, `description`, `servings`, `instructions`, and timestamps.

`createdAt` and `updatedAt` are managed by Spring Data's `@CreatedDate` / `@LastModifiedDate` via `@EntityListeners(AuditingEntityListener.class)`. The application code never sets them directly.

`instructions` is a single `TEXT` field storing the full cooking procedure as a string.

**Pro:** Straightforward to read, write, search, and display. No joins required to get the full recipe narrative.

**Con:** Structured step management (reorder steps, mark a step complete, add timers per step) would require replacing this field with a separate `recipe_steps` table. That is a breaking schema change once data exists. The current design bets that free-text instructions are sufficient for the foreseeable scope.

**Extensibility:** Adding new scalar fields (e.g. `prepTimeMinutes`, `cookTimeMinutes`, `difficultyLevel`) requires only a new column in `recipes` and a Liquibase changeset. No structural changes needed.

---

### Ingredient as a shared catalog entity

`Ingredient` is a standalone `@Entity` with a `UNIQUE` constraint on `name`. It exists independently of any individual recipe. The association is mediated by `RecipeIngredient`.

```
ingredients
  id   UUID  PK
  name VARCHAR  UNIQUE
```

The catalog is currently minimal by design. `name` is the only data stored at the catalog level. Every field that varies *per use* (how much, in what unit, preparation notes) lives on `RecipeIngredient` instead, keeping the catalog row stable and shareable.

#### How sharing works

When a recipe is created or updated, `RecipeServiceImpl.resolveIngredient()` runs a case-insensitive lookup:

```
findByNameIgnoreCase("garlic")
  → found  → reuse existing Ingredient row
  → not found → INSERT new Ingredient row, return it
```

The returned `Ingredient` is then wrapped in a new `RecipeIngredient` that carries the recipe-specific quantity and unit. The `Ingredient` row itself is never modified during this process — it is read-only from the recipe's perspective.

This means "garlic" in *Pasta Aglio e Olio* and "garlic" in *Chicken Tikka Masala* point to the same `ingredients` row:

```
ingredients
  id: c0000000-…-000012  name: garlic

recipe_ingredients
  recipe_id: <pasta>    ingredient_id: c0000000-…-000012  quantity: 4  unit: cloves
  recipe_id: <tikka>    ingredient_id: c0000000-…-000012  quantity: 6  unit: cloves
```

Renaming "garlic" to "fresh garlic" in the catalog row would immediately update what every recipe displays — no recipe rows need to change.

**Pro:** Searching by ingredient is a single indexed lookup on `ingredient.name`. The RSQL expression `ingredients.ingredient.name==*garlic*` translates to a join + index scan on `ingredients`, not a `LIKE` scan across every recipe's serialised ingredient list.

**Pro:** The catalog is self-healing. Recipes that use the same ingredient converge on the same row through the name-normalisation step, even when added independently.

**Con:** Two concurrent `POST /api/recipes` requests introducing the same new ingredient name can race on the `INSERT` and hit the `UNIQUE` constraint. The current code has no retry or `INSERT ... ON CONFLICT DO NOTHING` guard. Under low concurrency this is unlikely but it is a known gap. The fix is to replace the find-then-insert pattern with a single upsert.

**Con:** Name is the only identity key. If the same real-world ingredient is entered with two different spellings ("chilli" vs "chili"), the catalog accumulates two rows and search results are split. There is no deduplication or synonym support.

---

### RecipeIngredient as a rich join entity

The many-to-many between `Recipe` and `Ingredient` is not a plain `@ManyToMany`. It is modelled as an explicit `@Entity` (`RecipeIngredient`) with its own primary key and two extra payload fields.

```
recipe_ingredients
  id             UUID   PK
  recipe_id      UUID   FK → recipes
  ingredient_id  UUID   FK → ingredients
  quantity       VARCHAR(100)   e.g. "200", "4", "a handful"
  unit           VARCHAR(50)    e.g. "g", "cloves", "tbsp"
  UNIQUE (recipe_id, ingredient_id)
```

A plain `@ManyToMany` can only express "recipe X uses ingredient Y". It cannot carry quantity or unit, and it provides no natural place to add future line-level fields (preparation notes, optional flag, order). The explicit join entity solves all of these.

The `UNIQUE (recipe_id, ingredient_id)` constraint prevents the same ingredient appearing twice on one recipe, which would be ambiguous.

**Pro:** Quantity and unit live on the association, not duplicated into `ingredients`. Each recipe can specify different amounts of the same ingredient without touching the shared catalog row.

**Con:** Quantity and unit are untyped free-text strings. "200g", "200 g", and "200 grams" are three distinct strings. There is no unit-of-measure normalisation, so arithmetic across ingredient lines (total calories, scaling a recipe) is not possible without parsing.

---

### Extending ingredients to support macros

The shared catalog model is deliberately structured to make nutritional data a natural extension. Because `Ingredient` is a single normalised row — not an embedded string per recipe — macro data added to that row is automatically available across every recipe that references it.

#### Where macros belong: catalog vs. line

There are two places macros could live: on `Ingredient` (catalog level) or on `RecipeIngredient` (line level). The choice depends on what the macro represents.

| Data | Where it lives | Why |
|---|---|---|
| Calories per 100g | `ingredients` | A property of the ingredient itself, not of how much a recipe uses |
| Protein per 100g | `ingredients` | Same — a stable fact about the food |
| Calories contributed to this recipe | Computed | `(quantity_value / 100) × calories_per_100g` |
| Line-level notes ("finely diced") | `recipe_ingredients` | Varies per use |

Storing macros per 100g on `Ingredient` — not raw per-recipe totals — keeps the catalog consistent and makes scaling trivial: change the quantity, recompute the contribution. Storing a per-recipe calorie count would duplicate data and go stale if the macro values are ever corrected.

#### Schema changes required

**Step 1 — Add macro columns to `ingredients`:**

```sql
--changeset recime:002
ALTER TABLE ingredients
  ADD COLUMN calories_per_100g   NUMERIC(8,2),
  ADD COLUMN protein_per_100g    NUMERIC(8,2),
  ADD COLUMN carbs_per_100g      NUMERIC(8,2),
  ADD COLUMN fat_per_100g        NUMERIC(8,2),
  ADD COLUMN fibre_per_100g      NUMERIC(8,2);
```

All columns are nullable — existing ingredients remain valid without macro data. Population can be incremental (manual entry, a bulk import from a nutrition API, or a background job).

**Step 2 — Normalise quantity on `recipe_ingredients`:**

Macro calculations require numeric quantity. The current `quantity VARCHAR` and `unit VARCHAR` fields cannot be used in arithmetic directly.

```sql
--changeset recime:003
ALTER TABLE recipe_ingredients
  ADD COLUMN quantity_value NUMERIC(10,3),
  ADD COLUMN quantity_unit  VARCHAR(20);
```

Running both the old free-text fields and the new numeric fields in parallel during a migration period allows existing data to be backfilled without breakage. Once backfilled and validated, the old columns can be dropped in a later changeset.

#### Java entity changes required

Add macro fields to `Ingredient`:

```java
@Column(name = "calories_per_100g")
private BigDecimal caloriesPer100g;

@Column(name = "protein_per_100g")
private BigDecimal proteinPer100g;

@Column(name = "carbs_per_100g")
private BigDecimal carbsPer100g;

@Column(name = "fat_per_100g")
private BigDecimal fatPer100g;

@Column(name = "fibre_per_100g")
private BigDecimal fibrePer100g;
```

Add structured quantity fields to `RecipeIngredient`:

```java
@Column(name = "quantity_value", precision = 10, scale = 3)
private BigDecimal quantityValue;

@Column(name = "quantity_unit", length = 20)
private String quantityUnit;
```

`BigDecimal` is used instead of `double` to avoid floating-point rounding errors in calorie sums.

#### Computed totals per recipe

Recipe-level nutrition totals are not stored — they are computed at read time by summing across all ingredient lines:

```
totalCalories = Σ (quantityValue / 100) × ingredient.caloriesPer100g
               for each RecipeIngredient where both values are non-null
```

This can be implemented as a service method, a database view, or a derived field in the response DTO. A database view is preferable for search use cases (e.g. "recipes under 500 kcal"), since the filter can be applied before loading any entities:

```sql
CREATE VIEW recipe_nutrition AS
SELECT
  r.id AS recipe_id,
  SUM((ri.quantity_value / 100.0) * i.calories_per_100g) AS total_calories,
  SUM((ri.quantity_value / 100.0) * i.protein_per_100g)  AS total_protein,
  SUM((ri.quantity_value / 100.0) * i.carbs_per_100g)    AS total_carbs,
  SUM((ri.quantity_value / 100.0) * i.fat_per_100g)      AS total_fat
FROM recipes r
JOIN recipe_ingredients ri ON ri.recipe_id = r.id
JOIN ingredients i ON i.id = ri.ingredient_id
WHERE ri.quantity_value IS NOT NULL
  AND i.calories_per_100g IS NOT NULL
GROUP BY r.id;
```

The view result can be mapped to a read-only `@Entity` and joined into `RecipeResponse`, or exposed through a dedicated `/api/recipes/{id}/nutrition` endpoint to keep the main recipe payload lean.

#### Handling incomplete macro data

Not every ingredient will have macro data immediately. The design handles this via nullable columns and partial sums:

- A `RecipeResponse` can include a `nutritionComplete: boolean` flag indicating whether all ingredient lines have both numeric quantity and macro data.
- Totals can be returned as `null` (no data at all) or as a partial sum with a `missingIngredientCount` field so the UI can signal "estimated" values.
- The RSQL search could filter on `nutritionComplete==true` if the view or a denormalised flag is added to the `recipes` table.

#### API surface changes

| Endpoint | Change |
|---|---|
| `GET /api/recipes/{id}` | Add `nutrition` object to `RecipeResponse` (or keep separate) |
| `POST/PUT /api/recipes` | Accept optional `quantityValue`/`quantityUnit` on each ingredient line |
| `GET /api/ingredients/{id}` | New endpoint — expose macro data for catalog management |
| `PATCH /api/ingredients/{id}` | New endpoint — update macros for a single ingredient |
| `GET /api/recipes/search` | Support RSQL filters on nutrition view (e.g. `totalCalories=le=500`) |

The existing `IngredientRequest`/`IngredientResponse` DTOs would grow optional macro fields. Because the DTO layer is decoupled from the entity, none of these additions change how recipes are persisted — only what is returned and accepted.

---

### DietaryTag as an @ElementCollection enum

`Recipe` carries a `Set<DietaryTag>` stored via `@ElementCollection` in a `recipe_dietary_tags` join table. Tags are enum constants serialised as strings.

This is lighter than a full entity because dietary tags have no identity beyond their name — there is nothing meaningful to associate with "VEGAN" other than the label itself. An `@ElementCollection` gives a clean join table without the overhead of a separate `@Entity` class and repository.

Tags are modelled as a `Set` (not `List`) because ordering is irrelevant and duplicates are meaningless.

**Pro:** A recipe can carry any combination of tags simultaneously. Adding a new tag category (e.g. `LOW_CARB`) is a single-line enum change — no `ALTER TABLE`, no data migration.

**Con:** Removing or renaming an existing enum value (e.g. renaming `DAIRY_FREE` to `LACTOSE_FREE`) requires a data migration to update existing rows in `recipe_dietary_tags`, plus a code change. The enum is effectively an append-only list once data exists.

**Con:** Tags are stored as raw strings in the database. If an enum value is deleted from the Java code, existing rows become unmappable and will cause a deserialization error at runtime. There is no referential integrity between the string stored in `recipe_dietary_tags.tag` and the enum.

**Extensibility:** The `@ElementCollection` approach does not support tag metadata (e.g. a human-readable label, a description, an icon URL). If that were needed, `DietaryTag` would need to become a proper `@Entity` with its own table and repository — a meaningful refactor.

---

### DTO layer and MapStruct

The domain is separated from the API surface by a DTO layer:

| Direction                         | Mapping method              |
|-----------------------------------|-----------------------------|
| `RecipeRequest` → `Recipe`        | `toEntity(request)`         |
| `RecipeRequest` onto existing `Recipe` | `updateEntity(request, recipe)` |
| `Recipe` → `RecipeResponse`       | `toResponse(recipe)`        |
| `RecipeIngredient` → `IngredientResponse` | `toIngredientResponse(ri)` |

MapStruct generates the implementation at compile time. The mapper is configured as a Spring component (`componentModel = "spring"`) so it is injected normally.

The mapper explicitly ignores `id`, `createdAt`, `updatedAt`, and `ingredients` when mapping from a request to an entity. These fields are managed by the database, the JPA auditing listener, and the service's `attachIngredients` method respectively — not by the client payload.

**Pro:** The API contract (`RecipeRequest`/`RecipeResponse`) is fully decoupled from the persistence model (`Recipe`, `RecipeIngredient`, `Ingredient`). Adding an internal field (e.g. `softDeleted`) to `Recipe` does not automatically leak it into the response. Compile-time generation means mapping errors surface as build failures, not runtime NPEs.

**Con:** Any new field that should be part of the API contract must be added in three places: the entity, the DTO, and verified in the mapper (though MapStruct often infers the mapping automatically by name). This is boilerplate, but it is intentional — the separation forces a conscious decision about what is exposed.

**Extensibility:** Adding a new response field is adding it to `RecipeResponse` and the entity; MapStruct picks it up by convention if the names match. Adding a field that requires transformation (e.g. converting a duration in seconds to an `HH:mm` string) requires an explicit `@Mapping` annotation and possibly a converter method.

---

### Service layer coordination

`RecipeServiceImpl` is the only place that touches more than one repository. Controllers call the service; the service coordinates `RecipeRepository`, `IngredientRepository`, and `RecipeMapper`. No cross-repository logic escapes into controllers.

The key coordination responsibilities:

- **Ingredient resolution** (`resolveIngredient`): find-or-create an `Ingredient` by name, then build the `RecipeIngredient` link. This keeps the catalog consistent without requiring the client to know ingredient IDs.
- **Flush before re-attach** (in `update`): explicit `recipeRepository.flush()` after clearing ingredients and before adding new ones, to prevent Hibernate's INSERT-before-DELETE ordering from violating the `(recipe_id, ingredient_id)` unique constraint.
- **Orphan cleanup** (`ingredientRepository.deleteOrphaned()`): called after every update and delete to prune unreferenced `Ingredient` rows.

**Pro:** All write complexity is in one class, making it easy to reason about transaction boundaries and side effects. The `@Transactional` annotation on the service wraps each operation in a single transaction; partial failures roll back cleanly.

**Con:** As the domain grows, `RecipeServiceImpl` could accumulate too much responsibility. A natural split point would be extracting `IngredientService` (catalog management: resolve, rename, merge) and keeping `RecipeServiceImpl` focused on recipe lifecycle only.

**Extensibility:** Adding a new write operation (e.g. `duplicate`, `publish`, `archive`) means adding a method to the `RecipeService` interface and implementing it in `RecipeServiceImpl`. The existing repository and mapper infrastructure is reusable. No controller changes needed beyond wiring the new endpoint.

---

### Error handling

`GlobalExceptionHandler` (`@RestControllerAdvice`) centralises all error-to-HTTP-status translation:

| Exception                           | HTTP status | Notes |
|-------------------------------------|-------------|-------|
| `ResourceNotFoundException`         | 404         | Recipe not found by ID |
| `MethodArgumentNotValidException`   | 400         | Bean Validation failures (`@NotBlank`, `@Min`, etc.) |
| `HttpMessageNotReadableException`   | 400         | Malformed JSON or unknown enum value in body |
| `MethodArgumentTypeMismatchException` | 400       | Invalid path/query param type (e.g. non-UUID id) |
| `RSQLException`                     | 400         | RSQL parse error surfaced directly by the library |
| `InvalidFilterException`            | 400         | RSQL errors wrapped by the service layer |
| `Exception` (catch-all)             | 500         | Logged; message is not leaked to the client |

RSQL error messages are sanitised by `sanitizeRsqlMessage()` before being sent to the client — internal class names and stack fragments are stripped.

**Pro:** Controllers contain no try/catch. Every error path is in one place and produces a consistent `ErrorResponse` shape (`status`, `error`, `message`, `timestamp`).

**Con:** The `HttpMessageNotReadableException` handler assumes the cause is always a bad `DietaryTag` value, which is not true for other deserialization errors (e.g. a string where a number is expected). The message is slightly misleading in those cases.

**Extensibility:** New exception types map to new `@ExceptionHandler` methods. The `ErrorResponse` record is flat; richer error structures (e.g. per-field validation errors as a map) would require a new DTO.

---

## Backend (cookbook-api)

### Dietary tags as an enum set, not boolean flags

Recipes carry a `Set<DietaryTag>` stored in a `recipe_dietary_tags` join table rather than individual boolean columns (`isVegan`, `isGlutenFree`, etc.).

**Why:** A recipe can satisfy multiple dietary categories simultaneously (e.g. `VEGAN + GLUTEN_FREE`). Boolean flags scale poorly — adding a new category requires an ALTER TABLE. With an enum set, a new category is just a new enum value; no schema change is needed.

**Trade-off:** Querying "all vegan recipes" requires a join rather than a `WHERE is_vegan = true`. The join is straightforward and RSQL handles it transparently.

---

### Ingredient as a normalised entity, not an element collection

`Ingredient` is a first-class `@Entity` (with its own `ingredients` table and a `UNIQUE` constraint on `name`) rather than a `@ElementCollection` of strings.

**Why:** Normalisation avoids duplicate ingredient rows (e.g. "garlic" stored once, referenced by many recipes). It also enables efficient search by ingredient name via the `recipe_ingredients` join table. An element collection would embed strings inside the recipe row and make cross-recipe ingredient queries expensive or impossible at the SQL level.

**Trade-off:** `create`/`update` must resolve or create ingredients by name before persisting a `RecipeIngredient` link. The `resolveIngredient` helper handles this transparently (find-by-name-case-insensitive or insert).

---

### Ingredient matching is case-insensitive exact name match

`resolveIngredient` calls `findByNameIgnoreCase`. "Garlic" and "garlic" resolve to the same catalog entry.

**Why:** Prevents silent duplicates caused by capitalisation differences when recipes are created through the UI or API.

**Trade-off:** Fuzzy/partial matching (e.g. "chili" matching "chili powder") is intentionally deferred as a v2 concern. Exact normalised names are sufficient for the current scope.

---

### Orphaned ingredients are deleted after update/delete

After a recipe update or delete, `ingredientRepository.deleteOrphaned()` removes any `Ingredient` rows no longer referenced by any `RecipeIngredient`.

**Why:** Keeps the ingredient catalog clean. Without this, removed or replaced ingredients accumulate as unreachable rows.

**Trade-off:** The cleanup query runs on every mutation. It is cheap (a single DELETE WHERE NOT EXISTS) but adds one extra round-trip per write.

---

### Instructions stored as free text

The `instructions` column is a single `TEXT` field containing numbered steps as a prose string.

**Why:** Structured steps (an ordered list/array) would require a separate table or JSONB column, adding complexity without meaningfully improving the current search or display requirements.

**Trade-off:** Structured step management (reorder, individual step editing) would require a schema change. Considered a v2 enhancement.

---

### RSQL for search instead of hand-written Specifications

The `GET /api/recipes/search` endpoint accepts a free-form `filter` parameter using RSQL syntax, parsed by `rsql-jpa-specification`.

**Why:** RSQL gives clients expressive, composable queries (`title==*pasta*`, `dietaryTags=in=(VEGAN,GLUTEN_FREE);servings=le=4`) without the API needing to expose a separate query parameter for every possible field. Adding a new filterable field requires zero API changes.

**Trade-off:** RSQL syntax is less familiar than simple `?title=pasta` parameters. Invalid RSQL expressions return a `400` with a descriptive error message via `InvalidFilterException`.

---

### UUIDs as primary keys

All entity IDs use `UUID` generated by `GenerationType.UUID` (backed by PostgreSQL's `gen_random_uuid()`).

**Why:** UUIDs avoid sequential ID enumeration (a security concern with auto-increment integers) and are safe to generate client-side or across distributed environments.

**Trade-off:** UUIDs are larger (16 bytes vs 4–8 bytes) and slightly less cache-friendly than integer PKs. For this workload the difference is negligible.

---

### Schema managed by Liquibase; Hibernate in validate mode

`spring.jpa.hibernate.ddl-auto=validate` — Hibernate confirms the schema matches the entity model but never modifies it. All DDL is in `db/changelog/db.changelog.sql`.

**Why:** `ddl-auto=update` or `create-drop` silently mutate the database, which is dangerous in production and obscures the true schema history. Liquibase changesets are versioned, auditable, and repeatable.

**Trade-off:** Every schema change requires a new Liquibase changeset. This is intentional — it enforces deliberate, reviewable migrations.

---

### Full replace (PUT) rather than partial update (PATCH)

`PUT /api/recipes/{id}` replaces the entire recipe including its ingredient list.

**Why:** Partial updates with PATCH require a merge strategy for the ingredient list (add/remove individual items), which significantly complicates the client and service logic. Full replace is simpler, predictable, and sufficient for the current UI's edit form.

**Trade-off:** Clients must always send the complete recipe payload, even when changing only the title. Acceptable given the small payload size.

---

### Flush before re-attaching ingredients on update

During `update`, `recipeRepository.flush()` is called after `recipe.getIngredients().clear()` and before the new ingredients are added.

**Why:** Hibernate's default flush order executes INSERTs before DELETEs within a transaction. Without an explicit flush, re-using the same ingredient in an updated recipe triggers a `UNIQUE` constraint violation on `recipe_ingredients(recipe_id, ingredient_id)` because the old row has not been deleted yet when the new one is inserted.

---

### CORS restricted to localhost:3000

`CorsConfig` allows cross-origin requests only from `http://localhost:3000`.

**Why:** In the Docker Compose setup, Nginx proxies `/api` to the API container, so the browser never makes a direct cross-origin call and CORS is irrelevant. CORS is only needed when running the frontend dev server separately from the API. Restricting to `localhost:3000` avoids accidentally allowing arbitrary origins in a non-Docker setup.

---

### Integration tests use Testcontainers

`RecipeApiIntegrationTest` and `RecipeControllerIntegrationTest` spin up a real PostgreSQL container via Testcontainers.

**Why:** H2 in-memory databases behave differently from PostgreSQL (type handling, constraint evaluation, UUID generation). Testcontainers ensures tests run against the exact same database version used in production.

**Trade-off:** Integration tests require Docker to be running and are slower than unit tests. They are separated into `*IntegrationTest` classes and run via `mvn verify` (maven-failsafe) rather than `mvn test` (maven-surefire).

---

## Frontend (cookbook-web)

### TanStack Query for server state

All API calls go through TanStack Query (React Query v5) hooks (`useRecipes`, `useRecipe`, `useCreateRecipe`, etc.) rather than `useEffect` + `useState`.

**Why:** React Query handles caching, background refetching, loading/error states, and cache invalidation after mutations — all concerns that would require significant boilerplate with raw `useEffect`. The pattern also keeps components free of data-fetching logic.

---

### RSQL filter built client-side

The `SearchFilters` component constructs an RSQL expression string and sends it as the `filter` query parameter to `/api/recipes/search`.

**Why:** The backend's RSQL endpoint is generic; the frontend builds the query string from user-selected fields, operators, and values. This avoids a proliferation of dedicated filter endpoints and keeps search logic in one place (the RSQL expression).

---

### Vite dev proxy for `/api`

`vite.config.ts` proxies `/api/*` to `http://localhost:8080` during development.

**Why:** Eliminates CORS issues in local development without any special configuration. The frontend always calls relative paths (`/api/recipes`), so the same code works in dev (via Vite proxy) and production (via Nginx proxy) without environment-specific API base URLs.

---

### Page transition animations with Framer Motion

Route changes animate via `AnimatePresence` + `PageTransition` wrapper using Framer Motion.

**Why:** Provides visual continuity between page navigations, making the app feel less abrupt. The animation is defined once in `PageTransition.tsx` and applied consistently across all routes.

---

### No authentication

The application has no login, session, or JWT layer.

**Assumption:** This is a single-user or internal tool where authentication is out of scope. All API endpoints are publicly accessible.

---

### Ingredient catalog is shared and normalised

When a recipe is created or updated, ingredient names are matched case-insensitively against the shared catalog. If a name is new, it is inserted; otherwise the existing row is reused.

**Assumption:** Ingredient names are canonical (e.g. "garlic" is always "garlic"). The UI does not expose the ingredient catalog directly; it is managed implicitly through recipe forms.

---

### 20 seed recipes pre-loaded

The Liquibase changelog inserts 20 sample recipes with ingredients and dietary tags on first startup.

**Why:** Allows immediate exploration of the UI and API without manual data entry. The seed data covers a range of dietary tags and ingredient combinations to exercise search filters.

**Assumption:** Seed data is idempotent per Liquibase's changeset tracking — it runs exactly once.
