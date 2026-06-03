package com.recime.recipes;

import com.recime.recipes.domain.DietaryTag;
import com.recime.recipes.domain.Ingredient;
import com.recime.recipes.domain.Recipe;
import com.recime.recipes.domain.RecipeIngredient;
import com.recime.recipes.repository.IngredientRepository;
import com.recime.recipes.repository.RecipeRepository;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class RecipeApiIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @LocalServerPort int port;

    @Autowired RecipeRepository recipeRepository;
    @Autowired IngredientRepository ingredientRepository;

    @BeforeEach
    void setUp() {
        RestAssured.port    = port;
        RestAssured.basePath = "/api/recipes";
        recipeRepository.deleteAll();
        ingredientRepository.deleteAll();
    }

    // ── Create ────────────────────────────────────────────────────────────────

    @Nested
    class Create {

        @Test
        void validRequest_returns201WithAllFields() {
            given()
                .contentType(ContentType.JSON)
                .body("""
                    {
                      "title": "Pasta Primavera",
                      "description": "A classic Italian dish",
                      "servings": 4,
                      "dietaryTags": ["VEGETARIAN"],
                      "instructions": "Boil pasta, sauté vegetables, combine.",
                      "ingredients": [
                        { "name": "pasta",    "quantity": "200", "unit": "g"   },
                        { "name": "tomatoes", "quantity": "3",   "unit": "pcs" }
                      ]
                    }
                """)
            .when()
                .post()
            .then()
                .statusCode(201)
                .body("id",              notNullValue())
                .body("title",           equalTo("Pasta Primavera"))
                .body("description",     equalTo("A classic Italian dish"))
                .body("servings",        equalTo(4))
                .body("dietaryTags",     hasItem("VEGETARIAN"))
                .body("ingredients",     hasSize(2))
                .body("ingredients[0].name",     equalTo("pasta"))
                .body("ingredients[0].quantity", equalTo("200"))
                .body("ingredients[0].unit",     equalTo("g"))
                .body("createdAt",       notNullValue())
                .body("updatedAt",       notNullValue());
        }

        @Test
        void withoutIngredients_returns201WithEmptyList() {
            given()
                .contentType(ContentType.JSON)
                .body("""
                    { "title": "Simple Broth", "servings": 2 }
                """)
            .when()
                .post()
            .then()
                .statusCode(201)
                .body("ingredients", empty());
        }

        @Test
        void sharedIngredientName_deduplicatesCatalogEntry() {
            // Two recipes using the same ingredient name → one Ingredient row in DB
            given().contentType(ContentType.JSON)
                .body("""
                    { "title": "Garlic Bread", "servings": 2,
                      "ingredients": [{ "name": "garlic" }] }
                """).when().post().then().statusCode(201);

            given().contentType(ContentType.JSON)
                .body("""
                    { "title": "Garlic Pasta", "servings": 2,
                      "ingredients": [{ "name": "garlic" }] }
                """).when().post().then().statusCode(201);

            org.assertj.core.api.Assertions.assertThat(ingredientRepository.count()).isEqualTo(1);
        }

        @Test
        void blankTitle_returns400WithFieldHint() {
            given()
                .contentType(ContentType.JSON)
                .body("{ \"title\": \"  \", \"servings\": 2 }")
            .when().post()
            .then()
                .statusCode(400)
                .body("status",  equalTo(400))
                .body("error",   equalTo("Bad Request"))
                .body("message", containsString("title"));
        }

        @Test
        void zeroServings_returns400WithFieldHint() {
            given()
                .contentType(ContentType.JSON)
                .body("{ \"title\": \"Valid\", \"servings\": 0 }")
            .when().post()
            .then()
                .statusCode(400)
                .body("message", containsString("servings"));
        }

        @Test
        void unknownDietaryTag_returns400() {
            given()
                .contentType(ContentType.JSON)
                .body("{ \"title\": \"Test\", \"servings\": 1, \"dietaryTags\": [\"KETO\"] }")
            .when().post()
            .then().statusCode(400);
        }

        @Test
        void ingredientName_trimmedBeforeStorage() {
            given().contentType(ContentType.JSON)
                .body("""
                    { "title": "Pasta", "servings": 2,
                      "ingredients": [{ "name": "  garlic  " }] }
                """).when().post().then().statusCode(201);

            org.assertj.core.api.Assertions.assertThat(
                    ingredientRepository.findByNameIgnoreCase("garlic")).isPresent();
            org.assertj.core.api.Assertions.assertThat(
                    ingredientRepository.findByNameIgnoreCase("  garlic  ")).isEmpty();
        }

        @Test
        void absentDietaryTags_createsRecipeWithEmptyTagSet() {
            String id = given().contentType(ContentType.JSON)
                .body("{ \"title\": \"No Tags\", \"servings\": 2 }")
            .when().post()
            .then().statusCode(201).extract().path("id");

            given().when().get("/{id}", id)
            .then().statusCode(200).body("dietaryTags", empty());
        }

        @Test
        void negativeTitleLength_exceeding255Chars_returns400() {
            String longTitle = "A".repeat(256);
            given().contentType(ContentType.JSON)
                .body("{ \"title\": \"" + longTitle + "\", \"servings\": 2 }")
            .when().post()
            .then().statusCode(400).body("message", containsString("title"));
        }
    }

    // ── Read ──────────────────────────────────────────────────────────────────

    @Nested
    class Read {

        @Test
        void existingId_returns200WithAllFields() {
            Recipe saved = saveRecipe("Risotto", 4, Set.of(DietaryTag.VEGETARIAN), "arborio rice", "parmesan");

            given()
            .when().get("/{id}", saved.getId())
            .then()
                .statusCode(200)
                .body("id",          equalTo(saved.getId().toString()))
                .body("title",       equalTo("Risotto"))
                .body("servings",    equalTo(4))
                .body("dietaryTags", hasItem("VEGETARIAN"))
                .body("ingredients", hasSize(2));
        }

        @Test
        void unknownId_returns404WithErrorShape() {
            given()
            .when().get("/{id}", UUID.randomUUID())
            .then()
                .statusCode(404)
                .body("status",    equalTo(404))
                .body("error",     equalTo("Not Found"))
                .body("message",   notNullValue())
                .body("timestamp", notNullValue());
        }

        @Test
        void malformedUuid_returns400() {
            given()
            .when().get("/not-a-uuid")
            .then().statusCode(400);
        }

        @Test
        void ingredientResponseShape_includesAllFields() {
            given().contentType(ContentType.JSON)
                .body("""
                    { "title": "Boiled Egg", "servings": 1,
                      "ingredients": [{ "name": "egg", "quantity": "2", "unit": "pcs" }] }
                """).when().post().then().statusCode(201).extract().path("id");

            Recipe saved = recipeRepository.findAll().get(0);

            given()
            .when().get("/{id}", saved.getId())
            .then()
                .statusCode(200)
                .body("ingredients[0].ingredientId", notNullValue())
                .body("ingredients[0].name",         equalTo("egg"))
                .body("ingredients[0].quantity",     equalTo("2"))
                .body("ingredients[0].unit",         equalTo("pcs"));
        }

        @Test
        void optionalFields_nullWhenNotProvided() {
            given().contentType(ContentType.JSON)
                .body("{ \"title\": \"Minimal\", \"servings\": 1 }")
            .when().post().then().statusCode(201).extract().path("id");

            Recipe saved = recipeRepository.findAll().get(0);

            given()
            .when().get("/{id}", saved.getId())
            .then()
                .statusCode(200)
                .body("description",  nullValue())
                .body("instructions", nullValue())
                .body("ingredients",  empty())
                .body("dietaryTags",  empty());
        }
    }

    // ── Update ────────────────────────────────────────────────────────────────

    @Nested
    class Update {

        @Test
        void existingId_replacesAllFields() {
            Recipe saved = saveRecipe("Old Title", 2, Set.of(), "egg");

            given()
                .contentType(ContentType.JSON)
                .body("""
                    {
                      "title": "New Title",
                      "servings": 6,
                      "dietaryTags": ["VEGAN"],
                      "ingredients": [{ "name": "tofu" }]
                    }
                """)
            .when().put("/{id}", saved.getId())
            .then()
                .statusCode(200)
                .body("title",               equalTo("New Title"))
                .body("servings",            equalTo(6))
                .body("dietaryTags",         hasItem("VEGAN"))
                .body("ingredients",         hasSize(1))
                .body("ingredients[0].name", equalTo("tofu"));
        }

        @Test
        void update_clearsOldIngredientsAndTags() {
            Recipe saved = saveRecipe("Dish", 2, Set.of(DietaryTag.HALAL), "beef", "onion");

            given()
                .contentType(ContentType.JSON)
                .body("{ \"title\": \"Dish\", \"servings\": 2 }")
            .when().put("/{id}", saved.getId())
            .then()
                .statusCode(200)
                .body("ingredients", empty())
                .body("dietaryTags", empty());
        }

        @Test
        void unknownId_returns404() {
            given()
                .contentType(ContentType.JSON)
                .body("{ \"title\": \"X\", \"servings\": 1 }")
            .when().put("/{id}", UUID.randomUUID())
            .then().statusCode(404);
        }

        @Test
        void updateKeepingSameIngredient_doesNotCauseConstraintViolation() {
            // Regression guard for the flush-before-attach fix:
            // clear() + attachIngredients() with the same ingredient used to
            // trigger INSERT before DELETE on (recipe_id, ingredient_id).
            Recipe saved = saveRecipe("Omelette", 2, Set.of(), "eggs", "butter");

            given().contentType(ContentType.JSON)
                .body("""
                    { "title": "Omelette", "servings": 2,
                      "ingredients": [{ "name": "eggs" }, { "name": "butter" }] }
                """)
            .when().put("/{id}", saved.getId())
            .then()
                .statusCode(200)
                .body("ingredients", hasSize(2));
        }

        @Test
        void updateOnlyDescription_preservesIngredientsAndTags() {
            Recipe saved = saveRecipe("Salad", 2, Set.of(DietaryTag.VEGAN), "lettuce");

            given().contentType(ContentType.JSON)
                .body("""
                    { "title": "Salad", "servings": 2,
                      "description": "A fresh salad.",
                      "dietaryTags": ["VEGAN"],
                      "ingredients": [{ "name": "lettuce" }] }
                """)
            .when().put("/{id}", saved.getId())
            .then()
                .statusCode(200)
                .body("description",  equalTo("A fresh salad."))
                .body("dietaryTags",  hasItem("VEGAN"))
                .body("ingredients",  hasSize(1));
        }

        @Test
        void updateWithExplicitEmptyDietaryTags_clearsTags() {
            Recipe saved = saveRecipe("Taggy", 2, Set.of(DietaryTag.HALAL, DietaryTag.DAIRY_FREE));

            given().contentType(ContentType.JSON)
                .body("""
                    { "title": "Taggy", "servings": 2, "dietaryTags": [] }
                """)
            .when().put("/{id}", saved.getId())
            .then()
                .statusCode(200)
                .body("dietaryTags", empty());
        }

        @Test
        void updateDescription_canSetToNull() {
            String id = given().contentType(ContentType.JSON)
                .body("""
                    { "title": "Soup", "servings": 2, "description": "A warm soup." }
                """).when().post().then().statusCode(201).extract().path("id");

            given().contentType(ContentType.JSON)
                .body("{ \"title\": \"Soup\", \"servings\": 2 }")
            .when().put("/{id}", id)
            .then()
                .statusCode(200)
                .body("description", nullValue());
        }
    }

    // ── Delete ────────────────────────────────────────────────────────────────

    @Nested
    class Delete {

        @Test
        void existingId_returns204AndRecipeIsGone() {
            Recipe saved = saveRecipe("To Delete", 1, Set.of());

            given().when().delete("/{id}", saved.getId()).then().statusCode(204);
            given().when().get("/{id}",    saved.getId()).then().statusCode(404);
        }

        @Test
        void unknownId_returns404() {
            given().when().delete("/{id}", UUID.randomUUID()).then().statusCode(404);
        }

        @Test
        void deletingRecipe_removesItsOrphanedIngredients() {
            // "basil" is only used by this recipe — should be pruned on delete
            Recipe saved = saveRecipe("Pesto", 2, Set.of(), "basil", "pine nuts");
            org.assertj.core.api.Assertions.assertThat(ingredientRepository.count()).isEqualTo(2);

            given().when().delete("/{id}", saved.getId()).then().statusCode(204);

            org.assertj.core.api.Assertions.assertThat(ingredientRepository.count()).isZero();
        }

        @Test
        void deletingOneRecipe_keepsIngredientsSharedWithOtherRecipes() {
            // "garlic" is shared — deleting one recipe must not remove it from the catalog
            saveRecipe("Garlic Bread",  2, Set.of(), "garlic", "butter");
            Recipe other = saveRecipe("Garlic Pasta", 2, Set.of(), "garlic", "pasta");

            given().when().delete("/{id}", other.getId()).then().statusCode(204);

            // "butter" and "pasta" are orphaned; "garlic" must survive
            org.assertj.core.api.Assertions.assertThat(ingredientRepository.count()).isEqualTo(2); // garlic + butter
            org.assertj.core.api.Assertions.assertThat(
                    ingredientRepository.findByNameIgnoreCase("garlic")).isPresent();
        }
    }

    // ── Ingredient catalog ────────────────────────────────────────────────────

    @Nested
    class IngredientCatalog {

        @Test
        void updatingRecipe_removesIngredientsThatAreNoLongerUsed() {
            Recipe saved = saveRecipe("Omelette", 1, Set.of(), "eggs", "butter", "salt");
            org.assertj.core.api.Assertions.assertThat(ingredientRepository.count()).isEqualTo(3);

            given().contentType(ContentType.JSON)
                .body("""
                    { "title": "Omelette", "servings": 1,
                      "ingredients": [{ "name": "eggs" }] }
                """)
            .when().put("/{id}", saved.getId())
            .then().statusCode(200);

            // "butter" and "salt" are now orphaned
            org.assertj.core.api.Assertions.assertThat(ingredientRepository.count()).isEqualTo(1);
            org.assertj.core.api.Assertions.assertThat(
                    ingredientRepository.findByNameIgnoreCase("eggs")).isPresent();
        }

        @Test
        void updatingRecipe_keepsIngredientsThatAreStillUsedByOtherRecipes() {
            // "olive oil" is shared between two recipes
            saveRecipe("Bruschetta", 4, Set.of(), "bread", "olive oil");
            Recipe pasta = saveRecipe("Pasta", 2, Set.of(), "pasta", "olive oil");

            given().contentType(ContentType.JSON)
                .body("""
                    { "title": "Pasta", "servings": 2,
                      "ingredients": [{ "name": "pasta" }] }
                """)
            .when().put("/{id}", pasta.getId())
            .then().statusCode(200);

            // "olive oil" still belongs to Bruschetta — must not be deleted
            org.assertj.core.api.Assertions.assertThat(
                    ingredientRepository.findByNameIgnoreCase("olive oil")).isPresent();
        }
    }

    // ── Full lifecycle ────────────────────────────────────────────────────────

    @Nested
    class FullLifecycle {

        @Test
        void createReadUpdateDelete() {
            String id = given()
                .contentType(ContentType.JSON)
                .body("{ \"title\": \"Lifecycle Recipe\", \"servings\": 2 }")
            .when().post()
            .then().statusCode(201).extract().path("id");

            given().get("/{id}", id).then().statusCode(200)
                .body("title", equalTo("Lifecycle Recipe"));

            given().contentType(ContentType.JSON)
                .body("{ \"title\": \"Updated\", \"servings\": 4 }")
            .when().put("/{id}", id)
            .then().statusCode(200)
                .body("title",    equalTo("Updated"))
                .body("servings", equalTo(4));

            given().delete("/{id}", id).then().statusCode(204);
            given().get("/{id}",    id).then().statusCode(404);
        }
    }

    // ── Search / RSQL ─────────────────────────────────────────────────────────

    @Nested
    class Search {

        // ── No filter ─────────────────────────────────────────────────────────

        @Test
        void noFilter_returnsAllRecipesWithPageMetadata() {
            saveRecipe("Recipe A", 2, Set.of());
            saveRecipe("Recipe B", 4, Set.of());

            given().when().get("/search")
            .then()
                .statusCode(200)
                .body("content",       hasSize(2))
                .body("totalElements", equalTo(2))
                .body("totalPages",    equalTo(1))
                .body("number",        equalTo(0));
        }

        @Test
        void blankFilter_returnsAllRecipes() {
            saveRecipe("Recipe A", 2, Set.of());

            given().queryParam("filter", "")
            .when().get("/search")
            .then().statusCode(200).body("totalElements", equalTo(1));
        }

        // ── Title ─────────────────────────────────────────────────────────────

        @Test
        void titleContains_caseSensitiveWildcard() {
            saveRecipe("Spaghetti Carbonara", 4, Set.of());
            saveRecipe("Chicken Tikka",        4, Set.of());

            given().queryParam("filter", "title==*Spaghetti*")
            .when().get("/search")
            .then()
                .statusCode(200)
                .body("content",          hasSize(1))
                .body("content[0].title", equalTo("Spaghetti Carbonara"));
        }

        @Test
        void titleIsNot_excludesExactMatch() {
            saveRecipe("Garlic Bread", 2, Set.of());
            saveRecipe("Plain Toast",  2, Set.of());

            given().queryParam("filter", "title!=\"Garlic Bread\"")
            .when().get("/search")
            .then()
                .statusCode(200)
                .body("content",          hasSize(1))
                .body("content[0].title", equalTo("Plain Toast"));
        }

        // ── Servings ──────────────────────────────────────────────────────────

        @Test
        void servingsExact_returnsExactMatch() {
            saveRecipe("Solo Bowl",    1, Set.of());
            saveRecipe("Family Roast", 6, Set.of());

            given().queryParam("filter", "servings==6")
            .when().get("/search")
            .then()
                .statusCode(200)
                .body("content",          hasSize(1))
                .body("content[0].title", equalTo("Family Roast"));
        }

        @Test
        void servingsRange_greaterThanOrEqualAndLessThanOrEqual() {
            saveRecipe("Snack",       1, Set.of());
            saveRecipe("Dinner",      4, Set.of());
            saveRecipe("Party Feast", 10, Set.of());

            given().queryParam("filter", "servings=ge=2;servings=le=6")
            .when().get("/search")
            .then()
                .statusCode(200)
                .body("content",          hasSize(1))
                .body("content[0].title", equalTo("Dinner"));
        }

        @Test
        void servingsGreaterThan_strictBound() {
            saveRecipe("Small", 2, Set.of());
            saveRecipe("Large", 8, Set.of());

            given().queryParam("filter", "servings=gt=4")
            .when().get("/search")
            .then()
                .statusCode(200)
                .body("content",          hasSize(1))
                .body("content[0].title", equalTo("Large"));
        }

        // ── Dietary tags ──────────────────────────────────────────────────────

        @Test
        void dietaryTagsIn_singleTag_returnsOnlyMatching() {
            saveRecipe("Veggie Burger", 2, Set.of(DietaryTag.VEGETARIAN));
            saveRecipe("Beef Steak",    2, Set.of());

            given().queryParam("filter", "dietaryTags=in=(VEGETARIAN)")
            .when().get("/search")
            .then()
                .statusCode(200)
                .body("content",                  hasSize(1))
                .body("content[0].title",         equalTo("Veggie Burger"))
                .body("content[0].dietaryTags",   hasItem("VEGETARIAN"));
        }

        @Test
        void dietaryTagsIn_multipleTags_returnsRecipesMatchingAny() {
            saveRecipe("Vegan Salad",   2, Set.of(DietaryTag.VEGAN));
            saveRecipe("Veggie Wrap",   2, Set.of(DietaryTag.VEGETARIAN));
            saveRecipe("Beef Burger",   2, Set.of());

            given().queryParam("filter", "dietaryTags=in=(VEGAN,VEGETARIAN)")
            .when().get("/search")
            .then()
                .statusCode(200)
                .body("content", hasSize(2));
        }

        // ── Instructions ──────────────────────────────────────────────────────

        @Test
        void instructionsContains_matchesKeyword() {
            saveRecipeWithInstructions("Baked Chicken",  "Preheat oven to 200C and bake.");
            saveRecipeWithInstructions("Pan-fried Fish", "Fry in a pan for 5 minutes.");

            given().queryParam("filter", "instructions==*oven*")
            .when().get("/search")
            .then()
                .statusCode(200)
                .body("content",          hasSize(1))
                .body("content[0].title", equalTo("Baked Chicken"));
        }

        // ── Ingredients ───────────────────────────────────────────────────────

        @Test
        void ingredientName_exactMatch_returnsRecipeWithThatIngredient() {
            saveRecipe("Salmon Bowl", 2, Set.of(), "salmon");
            saveRecipe("Rice Bowl",   2, Set.of(), "rice");

            given().queryParam("filter", "ingredients.ingredient.name==salmon")
            .when().get("/search")
            .then()
                .statusCode(200)
                .body("content",          hasSize(1))
                .body("content[0].title", equalTo("Salmon Bowl"));
        }

        @Test
        void ingredientName_wildcardMatch_returnsPartialMatches() {
            saveRecipe("Chicken Broth",   2, Set.of(), "chicken stock");
            saveRecipe("Vegetable Broth", 2, Set.of(), "vegetable stock");
            saveRecipe("Plain Rice",      2, Set.of(), "rice");

            given().queryParam("filter", "ingredients.ingredient.name==*stock*")
            .when().get("/search")
            .then()
                .statusCode(200)
                .body("content", hasSize(2));
        }

        // ── Compound: AND (;) ─────────────────────────────────────────────────

        @Test
        void compoundAnd_tagAndServings_narrowsResults() {
            saveRecipe("Vegan Snack",  1, Set.of(DietaryTag.VEGAN));
            saveRecipe("Vegan Feast",  8, Set.of(DietaryTag.VEGAN));
            saveRecipe("Meat Feast",   8, Set.of());

            given().queryParam("filter", "dietaryTags=in=(VEGAN);servings=ge=4")
            .when().get("/search")
            .then()
                .statusCode(200)
                .body("content",          hasSize(1))
                .body("content[0].title", equalTo("Vegan Feast"));
        }

        @Test
        void compoundAnd_tagAndIngredient_requiresBothConditions() {
            saveRecipe("Vegan Salmon Bowl", 2, Set.of(DietaryTag.VEGAN),        "salmon");
            saveRecipe("Vegan Tofu Bowl",   2, Set.of(DietaryTag.VEGAN),        "tofu");
            saveRecipe("Salmon Salad",      2, Set.of(),                         "salmon");

            given().queryParam("filter", "dietaryTags=in=(VEGAN);ingredients.ingredient.name==salmon")
            .when().get("/search")
            .then()
                .statusCode(200)
                .body("content",          hasSize(1))
                .body("content[0].title", equalTo("Vegan Salmon Bowl"));
        }

        @Test
        void compoundAnd_threePredicates_allMustMatch() {
            saveRecipe("Target",  4, Set.of(DietaryTag.GLUTEN_FREE), "rice");
            saveRecipe("WrongTag",4, Set.of(DietaryTag.VEGAN),       "rice");
            saveRecipe("WrongSrv",2, Set.of(DietaryTag.GLUTEN_FREE), "rice");

            given().queryParam("filter",
                    "dietaryTags=in=(GLUTEN_FREE);servings==4;ingredients.ingredient.name==rice")
            .when().get("/search")
            .then()
                .statusCode(200)
                .body("content",          hasSize(1))
                .body("content[0].title", equalTo("Target"));
        }

        // ── Compound: OR (,) ──────────────────────────────────────────────────

        @Test
        void compoundOr_titleOrServings_returnsEither() {
            saveRecipe("Pasta",   2, Set.of());
            saveRecipe("Risotto", 6, Set.of());
            saveRecipe("Salad",   1, Set.of());

            given().queryParam("filter", "title==*Pasta*,servings==6")
            .when().get("/search")
            .then()
                .statusCode(200)
                .body("content", hasSize(2));
        }

        // ── Pagination ────────────────────────────────────────────────────────

        @Test
        void pagination_returnsCorrectPageAndMetadata() {
            for (int i = 1; i <= 7; i++) saveRecipe("Recipe " + i, 2, Set.of());

            given().queryParam("page", 0).queryParam("size", 3)
            .when().get("/search")
            .then()
                .statusCode(200)
                .body("content",       hasSize(3))
                .body("totalElements", equalTo(7))
                .body("totalPages",    equalTo(3))
                .body("number",        equalTo(0));

            given().queryParam("page", 2).queryParam("size", 3)
            .when().get("/search")
            .then()
                .statusCode(200)
                .body("content", hasSize(1))
                .body("number",  equalTo(2));
        }

        @Test
        void filteredPagination_paginatesFilteredResultSet() {
            for (int i = 1; i <= 5; i++) saveRecipe("Vegan Recipe " + i, 2, Set.of(DietaryTag.VEGAN));
            for (int i = 1; i <= 3; i++) saveRecipe("Meat Recipe "  + i, 2, Set.of());

            given()
                .queryParam("filter", "dietaryTags=in=(VEGAN)")
                .queryParam("page",   0)
                .queryParam("size",   3)
            .when().get("/search")
            .then()
                .statusCode(200)
                .body("totalElements", equalTo(5))
                .body("totalPages",    equalTo(2))
                .body("content",       hasSize(3));
        }

        // ── Error handling ────────────────────────────────────────────────────

        @Test
        void invalidRsqlSyntax_returns400WithMessage() {
            given().queryParam("filter", "title===badoperator")
            .when().get("/search")
            .then()
                .statusCode(400)
                .body("status",  equalTo(400))
                .body("error",   equalTo("Bad Request"))
                .body("message", containsString("filter"));
        }

        @Test
        void unknownFieldName_returns400WithMessage() {
            given().queryParam("filter", "nonexistentField==value")
            .when().get("/search")
            .then()
                .statusCode(400)
                .body("status",  equalTo(400))
                .body("error",   equalTo("Bad Request"));
        }

        // ── Description ───────────────────────────────────────────────────────

        @Test
        void descriptionContains_returnsMatchingRecipes() {
            saveRecipeWithDescription("Pasta", "A classic Italian dish with eggs.");
            saveRecipeWithDescription("Salad", "A fresh summer bowl.");

            given().queryParam("filter", "description==*Italian*")
            .when().get("/search")
            .then()
                .statusCode(200)
                .body("content",          hasSize(1))
                .body("content[0].title", equalTo("Pasta"));
        }

        @Test
        void descriptionAndTitle_compoundFilter_narrowsResults() {
            saveRecipeWithDescription("Pasta Carbonara",  "Classic Roman pasta.");
            saveRecipeWithDescription("Pasta Pomodoro",   "Simple tomato pasta.");
            saveRecipeWithDescription("Chicken Milanese", "Classic Italian chicken.");

            given().queryParam("filter", "title==*Pasta*;description==*Classic*")
            .when().get("/search")
            .then()
                .statusCode(200)
                .body("content",          hasSize(1))
                .body("content[0].title", equalTo("Pasta Carbonara"));
        }

        // ── Filter edge cases ─────────────────────────────────────────────────

        @Test
        void nullFilter_sameAsNoFilter_returnsAll() {
            saveRecipe("A", 1, Set.of());
            saveRecipe("B", 2, Set.of());

            given().queryParam("filter", (String) null)
            .when().get("/search")
            .then()
                .statusCode(200)
                .body("totalElements", equalTo(2));
        }

        @Test
        void wildcardOnly_matchesAllValuesForField() {
            saveRecipe("Pasta",   2, Set.of());
            saveRecipe("Risotto", 4, Set.of());

            given().queryParam("filter", "title==**")
            .when().get("/search")
            .then()
                .statusCode(200)
                .body("content", hasSize(2));
        }

        @Test
        void servingsLessThan_strictlyExcludesBoundaryValue() {
            saveRecipe("Small",  2, Set.of());
            saveRecipe("Medium", 4, Set.of());
            saveRecipe("Large",  8, Set.of());

            given().queryParam("filter", "servings=lt=4")
            .when().get("/search")
            .then()
                .statusCode(200)
                .body("content",          hasSize(1))
                .body("content[0].title", equalTo("Small"));
        }

        @Test
        void lastPageHasRemainderItems() {
            for (int i = 1; i <= 5; i++) saveRecipe("Recipe " + i, 2, Set.of());

            given().queryParam("page", 1).queryParam("size", 3)
            .when().get("/search")
            .then()
                .statusCode(200)
                .body("content",       hasSize(2))   // 5 total, page 1 of size 3 → 2 items
                .body("totalElements", equalTo(5))
                .body("totalPages",    equalTo(2))
                .body("number",        equalTo(1));
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Recipe saveRecipe(String title, int servings, Set<DietaryTag> tags, String... ingredientNames) {
        Recipe recipe = Recipe.builder()
                .title(title)
                .servings(servings)
                .dietaryTags(new HashSet<>(tags))
                .build();
        for (String name : ingredientNames) {
            Ingredient ing = ingredientRepository.findByNameIgnoreCase(name)
                    .orElseGet(() -> ingredientRepository.save(Ingredient.builder().name(name).build()));
            recipe.getIngredients().add(RecipeIngredient.builder()
                    .recipe(recipe).ingredient(ing).build());
        }
        return recipeRepository.save(recipe);
    }

    private void saveRecipeWithInstructions(String title, String instructions) {
        recipeRepository.save(Recipe.builder()
                .title(title).servings(2).instructions(instructions).build());
    }

    private void saveRecipeWithDescription(String title, String description) {
        recipeRepository.save(Recipe.builder()
                .title(title).servings(2).description(description).build());
    }
}
