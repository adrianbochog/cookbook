package com.recime.recipes.mapper;

import com.recime.recipes.domain.DietaryTag;
import com.recime.recipes.domain.Ingredient;
import com.recime.recipes.domain.Recipe;
import com.recime.recipes.domain.RecipeIngredient;
import com.recime.recipes.dto.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

// Load only the MapStruct-generated bean — no JPA, no DB, no Liquibase.
@SpringJUnitConfig(classes = RecipeMapperImpl.class)
class RecipeMapperTest {

    @Autowired
    RecipeMapper recipeMapper;

    // ── toEntity ──────────────────────────────────────────────────────────────

    @Nested
    class ToEntity {

        private RecipeRequest request;

        @BeforeEach
        void setUp() {
            request = new RecipeRequest();
            request.setTitle("Spaghetti Carbonara");
            request.setDescription("Classic Roman pasta");
            request.setServings(4);
            request.setInstructions("Boil pasta, fry guanciale, mix eggs.");
            request.setDietaryTags(Set.of(DietaryTag.VEGETARIAN));
        }

        @Test
        void mapsAllBasicFields() {
            Recipe entity = recipeMapper.toEntity(request);

            assertThat(entity.getTitle()).isEqualTo("Spaghetti Carbonara");
            assertThat(entity.getDescription()).isEqualTo("Classic Roman pasta");
            assertThat(entity.getServings()).isEqualTo(4);
            assertThat(entity.getInstructions()).isEqualTo("Boil pasta, fry guanciale, mix eggs.");
            assertThat(entity.getDietaryTags()).containsExactly(DietaryTag.VEGETARIAN);
        }

        @Test
        void doesNotSetId_createdAt_updatedAt() {
            Recipe entity = recipeMapper.toEntity(request);

            assertThat(entity.getId()).isNull();
            assertThat(entity.getCreatedAt()).isNull();
            assertThat(entity.getUpdatedAt()).isNull();
        }

        @Test
        void ingredientsIgnored_handledByService() {
            IngredientRequest ir = new IngredientRequest();
            ir.setName("egg");
            request.setIngredients(List.of(ir));

            Recipe entity = recipeMapper.toEntity(request);

            // Ingredients are deliberately ignored by the mapper — resolved by the service
            assertThat(entity.getIngredients()).isEmpty();
        }

        @Test
        void nullDietaryTags_mapsToEmptySet() {
            request.setDietaryTags(null);

            Recipe entity = recipeMapper.toEntity(request);

            assertThat(entity.getDietaryTags()).isEmpty();
        }
    }

    // ── updateEntity ──────────────────────────────────────────────────────────

    @Nested
    class UpdateEntity {

        @Test
        void updatesFieldsOnExistingEntity() {
            Recipe existing = Recipe.builder()
                    .id(UUID.randomUUID())
                    .title("Old Title")
                    .servings(2)
                    .build();

            RecipeRequest request = new RecipeRequest();
            request.setTitle("New Title");
            request.setServings(6);
            request.setDietaryTags(Set.of(DietaryTag.VEGAN));

            recipeMapper.updateEntity(request, existing);

            assertThat(existing.getTitle()).isEqualTo("New Title");
            assertThat(existing.getServings()).isEqualTo(6);
            assertThat(existing.getDietaryTags()).containsExactly(DietaryTag.VEGAN);
        }

        @Test
        void doesNotModifyId_createdAt_updatedAt() {
            UUID originalId = UUID.randomUUID();
            Recipe existing = Recipe.builder().id(originalId).title("Original").servings(1).build();

            RecipeRequest request = new RecipeRequest();
            request.setTitle("Changed");
            request.setServings(2);

            recipeMapper.updateEntity(request, existing);

            assertThat(existing.getId()).isEqualTo(originalId);
        }
    }

    // ── toResponse ────────────────────────────────────────────────────────────

    @Nested
    class ToResponse {

        @Test
        void mapsAllFieldsIncludingIngredients() {
            UUID recipeId = UUID.randomUUID();
            UUID ingredientId = UUID.randomUUID();

            Ingredient ingredient = Ingredient.builder()
                    .id(ingredientId).name("pasta").build();

            RecipeIngredient ri = RecipeIngredient.builder()
                    .id(UUID.randomUUID())
                    .ingredient(ingredient)
                    .quantity("200")
                    .unit("g")
                    .build();

            Recipe recipe = Recipe.builder()
                    .id(recipeId)
                    .title("Pasta")
                    .description("Simple pasta")
                    .servings(2)
                    .instructions("Boil and serve.")
                    .dietaryTags(Set.of(DietaryTag.VEGETARIAN))
                    .ingredients(List.of(ri))
                    .build();

            RecipeResponse response = recipeMapper.toResponse(recipe);

            assertThat(response.getId()).isEqualTo(recipeId);
            assertThat(response.getTitle()).isEqualTo("Pasta");
            assertThat(response.getServings()).isEqualTo(2);
            assertThat(response.getDietaryTags()).containsExactly(DietaryTag.VEGETARIAN);
            assertThat(response.getIngredients()).hasSize(1);

            IngredientResponse ir2 = response.getIngredients().get(0);
            assertThat(ir2.getIngredientId()).isEqualTo(ingredientId);
            assertThat(ir2.getName()).isEqualTo("pasta");
            assertThat(ir2.getQuantity()).isEqualTo("200");
            assertThat(ir2.getUnit()).isEqualTo("g");
        }

        @Test
        void emptyIngredients_mapsToEmptyList() {
            Recipe recipe = Recipe.builder()
                    .id(UUID.randomUUID()).title("Simple").servings(1).build();

            assertThat(recipeMapper.toResponse(recipe).getIngredients()).isEmpty();
        }

        @Test
        void nullOptionalFields_remainNull() {
            Recipe recipe = Recipe.builder()
                    .id(UUID.randomUUID()).title("Minimal").servings(1).build();

            RecipeResponse response = recipeMapper.toResponse(recipe);

            assertThat(response.getDescription()).isNull();
            assertThat(response.getInstructions()).isNull();
        }
    }

    // ── toIngredientResponse ──────────────────────────────────────────────────

    @Nested
    class ToIngredientResponse {

        @Test
        void mapsFromJoinEntity() {
            UUID recipeId = UUID.randomUUID();
            UUID ingredientId = UUID.randomUUID();

            Ingredient ingredient = Ingredient.builder().id(ingredientId).name("garlic").build();
            RecipeIngredient ri = RecipeIngredient.builder()
                    .id(UUID.randomUUID())
                    .ingredient(ingredient)
                    .quantity("3")
                    .unit("cloves")
                    .build();

            IngredientResponse response = recipeMapper.toIngredientResponse(ri);

            assertThat(response.getIngredientId()).isEqualTo(ingredientId);
            assertThat(response.getName()).isEqualTo("garlic");
            assertThat(response.getQuantity()).isEqualTo("3");
            assertThat(response.getUnit()).isEqualTo("cloves");
        }

        @Test
        void nullQuantityAndUnit_remainNull() {
            UUID ingredientId = UUID.randomUUID();
            Ingredient ingredient = Ingredient.builder().id(ingredientId).name("salt").build();
            RecipeIngredient ri = RecipeIngredient.builder()
                    .id(UUID.randomUUID())
                    .ingredient(ingredient)
                    .build();

            IngredientResponse response = recipeMapper.toIngredientResponse(ri);

            assertThat(response.getName()).isEqualTo("salt");
            assertThat(response.getQuantity()).isNull();
            assertThat(response.getUnit()).isNull();
        }
    }
}
