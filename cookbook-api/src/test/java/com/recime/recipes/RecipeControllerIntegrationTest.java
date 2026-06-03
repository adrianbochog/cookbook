package com.recime.recipes;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.recime.recipes.domain.DietaryTag;
import com.recime.recipes.domain.Ingredient;
import com.recime.recipes.domain.Recipe;
import com.recime.recipes.domain.RecipeIngredient;
import com.recime.recipes.dto.IngredientRequest;
import com.recime.recipes.dto.RecipeRequest;
import com.recime.recipes.repository.IngredientRepository;
import com.recime.recipes.repository.RecipeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class RecipeControllerIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IngredientRepository ingredientRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RecipeRepository recipeRepository;

    @BeforeEach
    void setUp() {
        recipeRepository.deleteAll();
        ingredientRepository.deleteAll();
    }

    // ── CRUD ─────────────────────────────────────────────────────────────────

    @Test
    void createRecipe_validRequest_returns201WithBody() throws Exception {
        RecipeRequest request = buildRequest("Pasta", 2, Set.of(DietaryTag.VEGETARIAN),
                List.of(ingredient("pasta"), ingredient("olive oil")));

        mockMvc.perform(post("/api/recipes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.title").value("Pasta"))
                .andExpect(jsonPath("$.servings").value(2))
                .andExpect(jsonPath("$.dietaryTags", hasItem("VEGETARIAN")))
                .andExpect(jsonPath("$.ingredients", hasSize(2)));
    }

    @Test
    void getRecipe_existingId_returns200() throws Exception {
        Recipe saved = saveRecipe("Risotto", 4, Set.of(), List.of("arborio rice", "parmesan"));

        mockMvc.perform(get("/api/recipes/{id}", saved.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Risotto"));
    }

    @Test
    void getRecipe_unknownId_returns404() throws Exception {
        mockMvc.perform(get("/api/recipes/{id}", UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void updateRecipe_existingId_replacesAllFields() throws Exception {
        Recipe saved = saveRecipe("Old Title", 2, Set.of(), List.of("ingredient-a"));
        RecipeRequest updated = buildRequest("New Title", 6, Set.of(DietaryTag.VEGAN),
                List.of(ingredient("ingredient-b")));

        mockMvc.perform(put("/api/recipes/{id}", saved.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updated)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("New Title"))
                .andExpect(jsonPath("$.servings").value(6))
                .andExpect(jsonPath("$.dietaryTags", hasItem("VEGAN")))
                .andExpect(jsonPath("$.ingredients[0].name").value("ingredient-b"));
    }

    @Test
    void deleteRecipe_existingId_returns204() throws Exception {
        Recipe saved = saveRecipe("To Delete", 1, Set.of(), List.of());

        mockMvc.perform(delete("/api/recipes/{id}", saved.getId()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/recipes/{id}", saved.getId()))
                .andExpect(status().isNotFound());
    }

    // ── Validation ────────────────────────────────────────────────────────────

    @Test
    void createRecipe_blankTitle_returns400() throws Exception {
        RecipeRequest request = buildRequest("   ", 2, Set.of(), List.of());

        mockMvc.perform(post("/api/recipes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("title")));
    }

    @Test
    void createRecipe_zeroServings_returns400() throws Exception {
        RecipeRequest request = buildRequest("Valid Title", 0, Set.of(), List.of());

        mockMvc.perform(post("/api/recipes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("servings")));
    }

    @Test
    void createRecipe_unknownDietaryTag_returns400() throws Exception {
        String badJson = """
                {"title":"Test","servings":2,"dietaryTags":["UNKNOWN_TAG"]}
                """;

        mockMvc.perform(post("/api/recipes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(badJson))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getRecipe_malformedUuid_returns400() throws Exception {
        mockMvc.perform(get("/api/recipes/not-a-uuid"))
                .andExpect(status().isBadRequest());
    }

    // ── Search ────────────────────────────────────────────────────────────────

    @Test
    void search_byTag_returnsOnlyMatchingRecipes() throws Exception {
        saveRecipe("Veggie Burger", 2, Set.of(DietaryTag.VEGETARIAN), List.of("bun", "patty"));
        saveRecipe("Beef Steak",    1, Set.of(),                        List.of("steak"));

        mockMvc.perform(get("/api/recipes/search").param("filter", "dietaryTags=in=(VEGETARIAN)"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].title").value("Veggie Burger"));
    }

    @Test
    void search_byServings_returnsOnlyMatchingRecipes() throws Exception {
        saveRecipe("Family Roast", 6, Set.of(), List.of("beef"));
        saveRecipe("Solo Bowl",    1, Set.of(), List.of("rice"));

        mockMvc.perform(get("/api/recipes/search").param("filter", "servings==6"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].title").value("Family Roast"));
    }

    @Test
    void search_includeIngredient_returnsRecipesWithThatIngredient() throws Exception {
        saveRecipe("Salmon Solo", 2, Set.of(), List.of("salmon"));
        saveRecipe("Plain Pasta", 2, Set.of(), List.of("pasta"));

        mockMvc.perform(get("/api/recipes/search").param("filter", "ingredients.ingredient.name==salmon"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].title").value("Salmon Solo"));
    }

    @Test
    void search_byTitleNotMatching_excludesNonMatchingRecipes() throws Exception {
        saveRecipe("Garlic Bread", 4, Set.of(), List.of("bread", "garlic"));
        saveRecipe("Plain Bread",  4, Set.of(), List.of("bread"));

        mockMvc.perform(get("/api/recipes/search").param("filter", "title!=*Garlic*"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].title").value("Plain Bread"));
    }

    @Test
    void search_byInstructionsKeyword_returnsMatchingRecipes() throws Exception {
        saveRecipeWithInstructions("Baked Chicken",  "Preheat oven to 200C. Bake for 40 minutes.");
        saveRecipeWithInstructions("Pan-fried Fish", "Fry in a pan for 5 minutes each side.");

        mockMvc.perform(get("/api/recipes/search").param("filter", "instructions==*oven*"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].title").value("Baked Chicken"));
    }

    @Test
    void search_compoundFilter_andCombinesPredicates() throws Exception {
        saveRecipe("Vegan Bowl",   2, Set.of(DietaryTag.VEGAN), List.of("rice"));
        saveRecipe("Vegan Feast",  6, Set.of(DietaryTag.VEGAN), List.of("tofu"));
        saveRecipe("Meat Feast",   6, Set.of(),                  List.of("beef"));

        mockMvc.perform(get("/api/recipes/search")
                        .param("filter", "dietaryTags=in=(VEGAN);servings=ge=4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].title").value("Vegan Feast"));
    }

    @Test
    void search_noFilters_returnsAllRecipesPagedByDefault() throws Exception {
        saveRecipe("Recipe A", 2, Set.of(), List.of());
        saveRecipe("Recipe B", 4, Set.of(), List.of());

        mockMvc.perform(get("/api/recipes/search"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void search_withPagination_returnsCorrectPage() throws Exception {
        for (int i = 1; i <= 5; i++) {
            saveRecipe("Recipe " + i, 2, Set.of(), List.of());
        }

        mockMvc.perform(get("/api/recipes/search")
                        .param("page", "0")
                        .param("size", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(3)))
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Recipe saveRecipe(String title, int servings, Set<DietaryTag> tags, List<String> ingredientNames) {
        Recipe recipe = Recipe.builder()
                .title(title)
                .servings(servings)
                .dietaryTags(new java.util.HashSet<>(tags))
                .build();
        ingredientNames.forEach(name -> {
            Ingredient ing = ingredientRepository.findByNameIgnoreCase(name)
                    .orElseGet(() -> ingredientRepository.save(Ingredient.builder().name(name).build()));
            recipe.getIngredients().add(RecipeIngredient.builder()
                    .recipe(recipe).ingredient(ing).build());
        });
        return recipeRepository.save(recipe);
    }

    private Recipe saveRecipeWithInstructions(String title, String instructions) {
        return recipeRepository.save(Recipe.builder()
                .title(title)
                .servings(2)
                .instructions(instructions)
                .build());
    }

    private RecipeRequest buildRequest(String title, int servings, Set<DietaryTag> tags,
                                       List<IngredientRequest> ingredients) {
        RecipeRequest r = new RecipeRequest();
        r.setTitle(title);
        r.setServings(servings);
        r.setDietaryTags(tags);
        r.setIngredients(ingredients);
        return r;
    }

    private IngredientRequest ingredient(String name) {
        IngredientRequest ir = new IngredientRequest();
        ir.setName(name);
        return ir;
    }
}
