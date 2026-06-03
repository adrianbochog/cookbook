# Cookbook API Guide

A practical reference for working with the ReciMe Cookbook REST API. Every operation is shown with a `curl` example, a sample response, and notes on edge cases that affect real usage.

---

## Contents

1. [Base URL and conventions](#1-base-url-and-conventions)
2. [Data model](#2-data-model)
3. [Create a recipe](#3-create-a-recipe)
4. [Get a recipe](#4-get-a-recipe)
5. [Update a recipe](#5-update-a-recipe)
6. [Delete a recipe](#6-delete-a-recipe)
7. [How ingredient reuse works](#7-how-ingredient-reuse-works)
8. [Search with RSQL](#8-search-with-rsql)
9. [Pagination and sorting](#9-pagination-and-sorting)
10. [Error reference](#10-error-reference)

---

## 1. Base URL and conventions

| Environment | Base URL |
|---|---|
| Local (Docker / manual) | `http://localhost:8080` |
| Swagger UI | `http://localhost:8080/swagger-ui.html` |

All endpoints are under the prefix `/api/recipes`.

**Request headers required for write operations:**

```
Content-Type: application/json
```

**Response format:** JSON. Timestamps are ISO-8601 strings in UTC (e.g. `"2024-11-01T14:32:00.123456Z"`).

**No authentication** is required. All endpoints are publicly accessible.

---

## 2. Data model

### Recipe fields

| Field | Type | Required | Constraints | Notes |
|---|---|---|---|---|
| `title` | string | Yes | 1–255 characters, non-blank | |
| `description` | string | No | max 2000 characters | `null` if omitted |
| `servings` | integer | Yes | ≥ 1 | |
| `instructions` | string | No | no length limit | Free text; `null` if omitted |
| `dietaryTags` | array of strings | No | valid enum values only | Defaults to `[]` if omitted |
| `ingredients` | array of ingredient objects | No | each ingredient must have a non-blank `name` | Defaults to `[]` if omitted |

### Ingredient fields (per line)

| Field | Type | Required | Notes |
|---|---|---|---|
| `name` | string | Yes | Case-insensitive; trimmed before storage |
| `quantity` | string | No | Free text — e.g. `"200"`, `"a handful"` |
| `unit` | string | No | Free text — e.g. `"g"`, `"cloves"`, `"tbsp"` |

### Valid `dietaryTags` values

`VEGETARIAN`, `VEGAN`, `PESCATARIAN`, `GLUTEN_FREE`, `DAIRY_FREE`, `NUT_FREE`, `HALAL`, `KOSHER`

Any other value returns `400 Bad Request`.

### Response shape (read)

When the API returns a recipe it includes additional read-only fields:

| Field | Type | Notes |
|---|---|---|
| `id` | UUID string | Assigned on creation |
| `ingredients[].ingredientId` | UUID string | The catalog ID of the ingredient |
| `createdAt` | ISO-8601 timestamp | Set on creation; never changes |
| `updatedAt` | ISO-8601 timestamp | Updated on every PUT |

---

## 3. Create a recipe

```
POST /api/recipes
```

Creates a new recipe and returns it with all server-assigned fields populated.

### Full example

```bash
curl -s -X POST http://localhost:8080/api/recipes \
  -H "Content-Type: application/json" \
  -d '{
    "title": "Spaghetti Carbonara",
    "description": "Classic Roman pasta with eggs, cheese, pancetta, and black pepper.",
    "servings": 4,
    "instructions": "1. Cook spaghetti in salted water. 2. Fry pancetta until crispy. 3. Whisk eggs with Pecorino. 4. Toss hot pasta off-heat with pancetta and egg mix. 5. Season with black pepper.",
    "dietaryTags": [],
    "ingredients": [
      { "name": "spaghetti",       "quantity": "400",  "unit": "g"      },
      { "name": "pancetta",        "quantity": "150",  "unit": "g"      },
      { "name": "eggs",            "quantity": "4",    "unit": "pcs"    },
      { "name": "pecorino romano", "quantity": "80",   "unit": "g"      },
      { "name": "black pepper",    "quantity": "1",    "unit": "tsp"    }
    ]
  }'
```

### Response `201 Created`

```json
{
  "id": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
  "title": "Spaghetti Carbonara",
  "description": "Classic Roman pasta with eggs, cheese, pancetta, and black pepper.",
  "servings": 4,
  "instructions": "1. Cook spaghetti in salted water. ...",
  "dietaryTags": [],
  "ingredients": [
    {
      "ingredientId": "a1b2c3d4-0000-0000-0000-000000000001",
      "name": "spaghetti",
      "quantity": "400",
      "unit": "g"
    },
    {
      "ingredientId": "a1b2c3d4-0000-0000-0000-000000000002",
      "name": "pancetta",
      "quantity": "150",
      "unit": "g"
    }
    /* ... remaining 3 ingredients omitted for brevity */
  ],
  "createdAt": "2024-11-01T14:32:00.123456Z",
  "updatedAt": "2024-11-01T14:32:00.123456Z"
}
```

> **Note — `ingredientId` values:** Each ingredient's `ingredientId` is the UUID of its row in the shared ingredient catalog, assigned at the time that ingredient name was first introduced. The values shown above are illustrative — actual UUIDs are random and will differ on every installation. If the pre-loaded seed data is present the IDs for seed ingredients are fixed, but for any ingredient you create yourself the ID is generated fresh.
>
> **Note — ingredient ordering:** The `ingredients` array has no guaranteed order. Do not rely on index position to identify a specific ingredient line.

### Minimal example (only required fields)

```bash
curl -s -X POST http://localhost:8080/api/recipes \
  -H "Content-Type: application/json" \
  -d '{ "title": "Simple Broth", "servings": 2 }'
```

Optional fields (`description`, `instructions`, `dietaryTags`, `ingredients`) are omitted entirely. The response will have `null` for the scalar optional fields and `[]` for the array fields.

### Validation rules

| Violation | Response |
|---|---|
| Missing or blank `title` | `400` — message includes `"title"` |
| `title` longer than 255 characters | `400` — message includes `"title"` |
| Missing `servings` | `400` — message includes `"servings"` |
| `servings` less than 1 | `400` — message includes `"servings"` |
| Blank ingredient `name` | `400` — message includes `"name"` |
| Unknown `dietaryTag` value | `400` — message lists all valid values |
| Malformed JSON body | `400` |

### What happens to ingredients

Each ingredient in the request body is matched against the shared ingredient catalog by name (case-insensitive, whitespace-trimmed). See [Section 7](#7-how-ingredient-reuse-works) for the full mechanics.

---

## 4. Get a recipe

```
GET /api/recipes/{id}
```

Fetches a single recipe by its UUID.

```bash
curl -s http://localhost:8080/api/recipes/3fa85f64-5717-4562-b3fc-2c963f66afa6
```

### Response `200 OK`

Same shape as the create response. All fields are always present; optional text fields are `null` when not set, arrays are `[]` when empty.

### Error cases

| Condition | Response |
|---|---|
| Recipe not found | `404 Not Found` |
| `id` is not a valid UUID | `400 Bad Request` |

---

## 5. Update a recipe

```
PUT /api/recipes/{id}
```

**Full replace.** Every field of the recipe is overwritten with the values in the request body — there is no partial update. The ingredient list and dietary tags are completely replaced, not merged.

### Rules for update

- The request body has the same structure and validation rules as `POST`.
- Fields omitted from the request body are treated as absent: optional text fields become `null`, tag and ingredient lists become `[]`.
- `id`, `createdAt`, and `updatedAt` are never accepted from the client. `updatedAt` is refreshed automatically by the JPA auditing listener.
- Ingredients in the new list are resolved against the shared catalog using the same find-or-create logic as `POST`. Ingredients removed from the list are cleaned up from the catalog if nothing else references them.

### Full example — changing title, servings, and ingredient list

```bash
curl -s -X PUT http://localhost:8080/api/recipes/3fa85f64-5717-4562-b3fc-2c963f66afa6 \
  -H "Content-Type: application/json" \
  -d '{
    "title": "Spaghetti Cacio e Pepe",
    "description": "Simpler Roman pasta — just cheese and pepper.",
    "servings": 2,
    "instructions": "1. Cook spaghetti. 2. Combine pasta water, Pecorino, and black pepper into a sauce. 3. Toss pasta in sauce.",
    "dietaryTags": ["VEGETARIAN"],
    "ingredients": [
      { "name": "spaghetti",       "quantity": "200", "unit": "g"   },
      { "name": "pecorino romano", "quantity": "60",  "unit": "g"   },
      { "name": "black pepper",    "quantity": "2",   "unit": "tsp" }
    ]
  }'
```

### Response `200 OK`

The updated recipe is returned. The original `createdAt` is preserved; `updatedAt` reflects the time of the update.

### Updating only one field

Because PUT is a full replace, you must always send the complete intended state of the recipe — not just the fields you want to change. To update only the description while keeping everything else:

```bash
# 1. Fetch the current state
curl -s http://localhost:8080/api/recipes/3fa85f64-5717-4562-b3fc-2c963f66afa6

# 2. Send back the full payload with the description changed
curl -s -X PUT http://localhost:8080/api/recipes/3fa85f64-5717-4562-b3fc-2c963f66afa6 \
  -H "Content-Type: application/json" \
  -d '{
    "title": "Spaghetti Cacio e Pepe",
    "servings": 2,
    "description": "Updated: a winter favourite.",
    "dietaryTags": ["VEGETARIAN"],
    "ingredients": [
      { "name": "spaghetti",       "quantity": "200", "unit": "g"   },
      { "name": "pecorino romano", "quantity": "60",  "unit": "g"   },
      { "name": "black pepper",    "quantity": "2",   "unit": "tsp" }
    ]
  }'
```

### Clearing optional fields

To remove an optional value, omit the field (or send it as `null`):

```bash
# Remove description and all dietary tags
curl -s -X PUT http://localhost:8080/api/recipes/3fa85f64-5717-4562-b3fc-2c963f66afa6 \
  -H "Content-Type: application/json" \
  -d '{
    "title": "Spaghetti Cacio e Pepe",
    "servings": 2,
    "ingredients": [
      { "name": "spaghetti" },
      { "name": "pecorino romano" },
      { "name": "black pepper" }
    ]
  }'
```

`description`, `instructions`, and `dietaryTags` will be `null` / `[]` in the response.

### Reusing the same ingredients in an update

If the updated ingredient list contains an ingredient that was already on the recipe, it is handled correctly — the old line is removed and a new one is created pointing to the same catalog entry. This is safe because the service explicitly flushes pending deletes to the database before inserting new ingredient lines, avoiding a unique-constraint violation on `(recipe_id, ingredient_id)`.

### Error cases

| Condition | Response |
|---|---|
| Recipe not found | `404 Not Found` |
| Validation failure | `400 Bad Request` |

---

## 6. Delete a recipe

```
DELETE /api/recipes/{id}
```

Permanently deletes the recipe and cascades to its dietary tags and ingredient lines. Ingredients in the shared catalog that are no longer referenced by any recipe are automatically pruned.

```bash
curl -s -X DELETE http://localhost:8080/api/recipes/3fa85f64-5717-4562-b3fc-2c963f66afa6
```

### Response `204 No Content`

No body. Attempting to `GET` the recipe after deletion returns `404`.

### Shared ingredient preservation

If a deleted recipe shared an ingredient with another recipe, that ingredient remains in the catalog. Only ingredients that become fully unreferenced after the deletion are removed.

**Example:**

```
Before deletion:
  "Garlic Bread"  uses → garlic, butter
  "Garlic Pasta"  uses → garlic, pasta

Delete "Garlic Pasta":
  → pasta is orphaned → deleted from catalog
  → garlic still referenced by "Garlic Bread" → kept
  → butter still referenced by "Garlic Bread" → kept
```

### Error cases

| Condition | Response |
|---|---|
| Recipe not found | `404 Not Found` |
| `id` is not a valid UUID | `400 Bad Request` |

---

## 7. How ingredient reuse works

The API maintains a shared ingredient catalog. When you name an ingredient in a `POST` or `PUT` request, the API does not blindly create a new row — it first checks whether that name already exists.

### The resolution process

For each ingredient line in the request body, the service runs:

```
1. Trim whitespace from name ("  garlic  " → "garlic")
2. Case-insensitive lookup: SELECT * FROM ingredients WHERE LOWER(name) = LOWER('garlic')
3a. Found  → reuse the existing catalog row
3b. Not found → INSERT a new row into the ingredients table
4. Create a recipe_ingredients row linking this recipe to the ingredient,
   with the specified quantity and unit
```

This happens for every ingredient on every create and update. The catalog grows on demand — you never need to pre-register ingredients.

### Practical consequences

**Same ingredient, multiple recipes:** "garlic" in *Garlic Bread* and "garlic" in *Pasta Aglio e Olio* are backed by the same `ingredients` row. The ingredient catalog deduplicated — you can search across all recipes by ingredient name without duplication.

**Case does not matter:** "Garlic", "garlic", and "GARLIC" all resolve to the same catalog entry. Whichever casing was used when the ingredient was first created is the stored canonical name.

**Whitespace is stripped:** Sending `"  garlic  "` is equivalent to sending `"garlic"`.

**Quantity and unit vary per recipe:** Even though the `Ingredient` row is shared, the `quantity` and `unit` on each `recipe_ingredients` row are independent. *Garlic Bread* can use `"4 cloves"` while *Pasta Aglio e Olio* uses `"6 cloves"` — they point to the same ingredient but have different amounts.

**Orphan cleanup:** When a recipe is updated or deleted, any ingredient that is no longer referenced by any recipe is automatically removed from the catalog. This keeps the catalog clean without any manual intervention.

### Example: three recipes sharing ingredients

```bash
# Recipe 1 — introduces "garlic" and "olive oil" to the catalog
curl -s -X POST http://localhost:8080/api/recipes \
  -H "Content-Type: application/json" \
  -d '{
    "title": "Garlic Bread",
    "servings": 4,
    "ingredients": [
      { "name": "garlic",     "quantity": "4",  "unit": "cloves" },
      { "name": "olive oil",  "quantity": "30", "unit": "ml"     },
      { "name": "bread",      "quantity": "1",  "unit": "loaf"   }
    ]
  }'

# Recipe 2 — "garlic" and "olive oil" are REUSED from the catalog
curl -s -X POST http://localhost:8080/api/recipes \
  -H "Content-Type: application/json" \
  -d '{
    "title": "Pasta Aglio e Olio",
    "servings": 2,
    "ingredients": [
      { "name": "spaghetti",  "quantity": "200", "unit": "g"      },
      { "name": "garlic",     "quantity": "6",   "unit": "cloves" },
      { "name": "olive oil",  "quantity": "60",  "unit": "ml"     }
    ]
  }'

# Recipe 3 — "garlic" reused again; "chili flakes" is new
curl -s -X POST http://localhost:8080/api/recipes \
  -H "Content-Type: application/json" \
  -d '{
    "title": "Garlic Chili Prawns",
    "servings": 2,
    "ingredients": [
      { "name": "prawns",       "quantity": "300", "unit": "g"   },
      { "name": "garlic",       "quantity": "3",   "unit": "cloves" },
      { "name": "chili flakes", "quantity": "0.5", "unit": "tsp" },
      { "name": "olive oil",    "quantity": "20",  "unit": "ml"  }
    ]
  }'
```

After all three creates, the `ingredients` catalog contains exactly **6 rows**: garlic, olive oil, bread, spaghetti, prawns, chili flakes — not 10 (one per ingredient line).

### Example: orphan cleanup on update

```bash
# Pasta was created with: spaghetti, garlic, olive oil
# Update it to use only: spaghetti, garlic (removing olive oil)
curl -s -X PUT http://localhost:8080/api/recipes/<pasta-id> \
  -H "Content-Type: application/json" \
  -d '{
    "title": "Pasta Aglio e Olio",
    "servings": 2,
    "ingredients": [
      { "name": "spaghetti", "quantity": "200", "unit": "g"      },
      { "name": "garlic",    "quantity": "6",   "unit": "cloves" }
    ]
  }'
```

After this update, "olive oil" is checked: it is still referenced by *Garlic Bread* and *Garlic Chili Prawns*, so it stays. If it were referenced by no other recipe, it would be deleted from the catalog automatically.

### Example: orphan cleanup on delete

```bash
# Delete Garlic Chili Prawns
curl -s -X DELETE http://localhost:8080/api/recipes/<prawns-id>
```

After deletion:
- "prawns" and "chili flakes" are now unreferenced → removed from catalog
- "garlic" is still used by *Garlic Bread* and *Pasta Aglio e Olio* → kept
- "olive oil" is still used by *Garlic Bread* → kept

---

## 8. Search with RSQL

```
GET /api/recipes/search?filter=<rsql-expression>
```

The search endpoint accepts a `filter` query parameter written in [RSQL](https://github.com/jirutka/rsql-parser) — a compact query language where predicates are composed with AND (`;`) and OR (`,`) operators. Omitting `filter` (or sending it blank) returns all recipes.

### Case sensitivity

> **String comparisons are case-sensitive.** The `==` and `!=` operators translate to SQL `LIKE` on PostgreSQL, which is case-sensitive by default. `title==*chicken*` will **not** match a recipe titled "Chicken Tikka Masala". Use the exact casing that is stored — `title==*Chicken*`.
>
> Ingredient names in the seed data are stored lowercase (e.g. `garlic`, `olive oil`), so `ingredients.ingredient.name==garlic` and `ingredients.ingredient.name==*garlic*` work as expected. Recipe titles use title-case (e.g. "Mushroom Risotto"), so title searches must match that casing.

### Operators

| Operator | Meaning | Example |
|---|---|---|
| `==` | equals (or wildcard match with `*`) | `title==*Pasta*` |
| `!=` | not equals (also supports wildcards) | `title!="Garlic Bread"`, `title!=*Garlic*` |
| `=lt=` | less than | `servings=lt=4` |
| `=le=` | less than or equal | `servings=le=4` |
| `=gt=` | greater than | `servings=gt=2` |
| `=ge=` | greater than or equal | `servings=ge=2` |
| `=in=` | value is in list | `dietaryTags=in=(VEGAN,VEGETARIAN)` |
| `;` | AND — both predicates must match | `title==*Pasta*;servings=le=4` |
| `,` | OR — either predicate matches | `title==*Pasta*,title==*Risotto*` |

`*` is a wildcard that matches any sequence of characters. `title==*Pasta*` matches any title containing "Pasta".

### Filterable fields

| Field | Type | Example filter |
|---|---|---|
| `title` | string | `title==*Chicken*` |
| `description` | string | `description==*Italian*` |
| `instructions` | string | `instructions==*oven*` |
| `servings` | integer | `servings=le=4` |
| `dietaryTags` | enum set | `dietaryTags=in=(VEGAN,GLUTEN_FREE)` |
| `ingredients.ingredient.name` | string (nested) | `ingredients.ingredient.name==*garlic*` |

### Examples

#### Find recipes by title keyword

```bash
# Matches "Chicken Tikka Masala", "Butter Chicken", etc. (case-sensitive)
curl -s "http://localhost:8080/api/recipes/search?filter=title==*Chicken*"
```

#### Find recipes for a specific number of servings

```bash
curl -s "http://localhost:8080/api/recipes/search?filter=servings==4"
```

#### Find recipes serving 2 to 4 people

```bash
curl -s "http://localhost:8080/api/recipes/search?filter=servings=ge=2;servings=le=4"
```

#### Find vegan recipes

```bash
curl -s "http://localhost:8080/api/recipes/search?filter=dietaryTags=in=(VEGAN)"
```

#### Find recipes tagged as either vegan or vegetarian

```bash
curl -s "http://localhost:8080/api/recipes/search?filter=dietaryTags=in=(VEGAN,VEGETARIAN)"
```

#### Find recipes by ingredient

```bash
# Exact ingredient name
curl -s "http://localhost:8080/api/recipes/search?filter=ingredients.ingredient.name==garlic"

# Partial ingredient name
curl -s "http://localhost:8080/api/recipes/search?filter=ingredients.ingredient.name==*stock*"
```

#### Find recipes that mention "oven" in the instructions

```bash
curl -s "http://localhost:8080/api/recipes/search?filter=instructions==*oven*"
```

#### Compound AND: vegan recipes serving at most 4

```bash
curl -s "http://localhost:8080/api/recipes/search?filter=dietaryTags=in=(VEGAN);servings=le=4"
```

#### Compound AND: vegan recipes that use garlic

```bash
curl -s "http://localhost:8080/api/recipes/search?filter=dietaryTags=in=(VEGAN);ingredients.ingredient.name==garlic"
```

#### Three-predicate AND: gluten-free, serves 4, contains rice

```bash
curl -s "http://localhost:8080/api/recipes/search?filter=dietaryTags=in=(GLUTEN_FREE);servings==4;ingredients.ingredient.name==rice"
```

#### Compound OR: recipes titled "pasta" or "risotto"

```bash
# Case-sensitive — must match stored title casing
curl -s "http://localhost:8080/api/recipes/search?filter=title==*Pasta*,title==*Risotto*"
```

#### Exclude a specific recipe by title

```bash
curl -s 'http://localhost:8080/api/recipes/search?filter=title!="Garlic Bread"'
```

#### Return all recipes (no filter)

```bash
curl -s "http://localhost:8080/api/recipes/search"
```

### Invalid filter expressions

A malformed RSQL string or a reference to a non-existent field returns `400 Bad Request`:

```bash
# Bad operator
curl -s "http://localhost:8080/api/recipes/search?filter=title===wrong"
# → 400: { "status": 400, "error": "Bad Request", "message": "Invalid filter: ..." }

# Unknown field
curl -s "http://localhost:8080/api/recipes/search?filter=nonexistent==value"
# → 400
```

---

## 9. Pagination and sorting

The search endpoint supports standard Spring Data pagination parameters.

| Parameter | Default | Description |
|---|---|---|
| `page` | `0` | Zero-based page number |
| `size` | `20` | Number of results per page |
| `sort` | `createdAt,desc` | Sort field and direction (`asc` or `desc`) |

### Response envelope

```json
{
  "content": [ /* array of recipe objects */ ],
  "totalElements": 42,
  "totalPages": 3,
  "number": 0,
  "size": 20
}
```

| Field | Description |
|---|---|
| `content` | The recipes on the current page |
| `totalElements` | Total number of recipes matching the filter |
| `totalPages` | Total number of pages at the current `size` |
| `number` | The current page index (zero-based) |
| `size` | The requested page size |

### Examples

#### First page of 10 results

```bash
curl -s "http://localhost:8080/api/recipes/search?page=0&size=10"
```

#### Second page

```bash
curl -s "http://localhost:8080/api/recipes/search?page=1&size=10"
```

#### Sort by title ascending

```bash
curl -s "http://localhost:8080/api/recipes/search?sort=title,asc"
```

#### Filtered search with pagination

```bash
curl -s "http://localhost:8080/api/recipes/search?filter=dietaryTags=in=(VEGAN)&page=0&size=5&sort=title,asc"
```

`totalElements` and `totalPages` always reflect the filtered result set — pagination is applied after filtering.

---

## 10. Error reference

All error responses share the same shape:

```json
{
  "status": 404,
  "error": "Not Found",
  "message": "Recipe not found with id: 3fa85f64-5717-4562-b3fc-2c963f66afa6",
  "timestamp": "2024-11-01T14:35:00.000Z"
}
```

### Status codes

| HTTP status | When it occurs |
|---|---|
| `201 Created` | `POST` succeeded |
| `200 OK` | `GET` or `PUT` succeeded |
| `204 No Content` | `DELETE` succeeded |
| `400 Bad Request` | Validation failure, malformed body, unknown enum value, invalid UUID, malformed RSQL expression, or unknown RSQL field |
| `404 Not Found` | Recipe ID does not exist |
| `500 Internal Server Error` | Unexpected server error (message is not leaked to the client) |

### Common `400` scenarios

**Blank title:**
```json
{ "status": 400, "error": "Bad Request", "message": "title: Title is required", "timestamp": "..." }
```

**Servings out of range:**
```json
{ "status": 400, "error": "Bad Request", "message": "servings: Servings must be at least 1", "timestamp": "..." }
```

**Unknown dietary tag:**
```json
{
  "status": 400,
  "error": "Bad Request",
  "message": "Malformed request body. Valid dietaryTags values are: VEGETARIAN, VEGAN, PESCATARIAN, GLUTEN_FREE, DAIRY_FREE, NUT_FREE, HALAL, KOSHER.",
  "timestamp": "..."
}
```

**Invalid RSQL expression:**
```json
{
  "status": 400,
  "error": "Bad Request",
  "message": "Invalid filter: unexpected token at ...",
  "timestamp": "..."
}
```

**Recipe not found:**
```json
{
  "status": 404,
  "error": "Not Found",
  "message": "Recipe not found with id: 3fa85f64-5717-4562-b3fc-2c963f66afa6",
  "timestamp": "..."
}
```
