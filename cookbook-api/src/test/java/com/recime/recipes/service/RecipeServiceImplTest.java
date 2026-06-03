package com.recime.recipes.service;

import com.recime.recipes.domain.DietaryTag;
import com.recime.recipes.domain.Ingredient;
import com.recime.recipes.domain.Recipe;
import com.recime.recipes.domain.RecipeIngredient;
import com.recime.recipes.dto.IngredientRequest;
import com.recime.recipes.dto.RecipeRequest;
import com.recime.recipes.dto.RecipeResponse;
import com.recime.recipes.exception.ResourceNotFoundException;
import com.recime.recipes.mapper.RecipeMapper;
import com.recime.recipes.repository.IngredientRepository;
import com.recime.recipes.repository.RecipeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.InOrder;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RecipeServiceImplTest {

    @Mock RecipeRepository recipeRepository;
    @Mock IngredientRepository ingredientRepository;
    @Mock RecipeMapper recipeMapper;
    @InjectMocks RecipeServiceImpl recipeService;

    private UUID id;
    private Recipe recipe;
    private RecipeRequest request;
    private RecipeResponse response;

    @BeforeEach
    void setUp() {
        id = UUID.randomUUID();

        recipe = Recipe.builder()
                .id(id).title("Pasta").servings(2)
                .dietaryTags(Set.of(DietaryTag.VEGETARIAN))
                .ingredients(new ArrayList<>())
                .build();

        request = new RecipeRequest();
        request.setTitle("Pasta");
        request.setServings(2);
        request.setDietaryTags(Set.of(DietaryTag.VEGETARIAN));

        response = RecipeResponse.builder()
                .id(id).title("Pasta").servings(2)
                .dietaryTags(Set.of(DietaryTag.VEGETARIAN))
                .ingredients(List.of())
                .build();
    }

    // ── create ────────────────────────────────────────────────────────────────

    @Nested
    class Create {

        @Test
        void mapsRequestSavesAndReturnsResponse() {
            when(recipeMapper.toEntity(request)).thenReturn(recipe);
            when(recipeRepository.save(any())).thenReturn(recipe);
            when(recipeMapper.toResponse(recipe)).thenReturn(response);

            RecipeResponse result = recipeService.create(request);

            assertThat(result).isEqualTo(response);
            verify(recipeMapper).toEntity(request);
            verify(recipeRepository).save(any(Recipe.class));
            verify(recipeMapper).toResponse(recipe);
        }

        @Test
        void idIsNullBeforePersist_hibernateAssignsOnSave() {
            // The recipe returned by toEntity has no ID — Hibernate assigns it during save()
            Recipe noIdRecipe = Recipe.builder().title("Pasta").servings(2).ingredients(new ArrayList<>()).build();
            when(recipeMapper.toEntity(request)).thenReturn(noIdRecipe);
            when(recipeRepository.save(any())).thenReturn(noIdRecipe);
            when(recipeMapper.toResponse(any())).thenReturn(response);

            recipeService.create(request);

            ArgumentCaptor<Recipe> captor = ArgumentCaptor.forClass(Recipe.class);
            verify(recipeRepository).save(captor.capture());
            // Service no longer pre-sets the ID; @GeneratedValue handles it at persist time
            assertThat(captor.getValue().getId()).isNull();
        }

        @Test
        void withIngredients_resolvesIngredientAndCreatesJoinEntity() {
            IngredientRequest ir = new IngredientRequest();
            ir.setName("garlic");
            request.setIngredients(List.of(ir));

            Ingredient ingredient = Ingredient.builder().id(UUID.randomUUID()).name("garlic").build();
            when(recipeMapper.toEntity(request)).thenReturn(recipe);
            when(ingredientRepository.findByNameIgnoreCase("garlic")).thenReturn(Optional.of(ingredient));
            when(recipeRepository.save(any())).thenReturn(recipe);
            when(recipeMapper.toResponse(recipe)).thenReturn(response);

            recipeService.create(request);

            assertThat(recipe.getIngredients()).hasSize(1);
            RecipeIngredient ri = recipe.getIngredients().get(0);
            assertThat(ri.getIngredient()).isEqualTo(ingredient);
            assertThat(ri.getRecipe()).isEqualTo(recipe);
        }

        @Test
        void withIngredients_createsNewIngredientWhenNotInCatalog() {
            IngredientRequest ir = new IngredientRequest();
            ir.setName("saffron");
            request.setIngredients(List.of(ir));

            Ingredient savedIngredient = Ingredient.builder().id(UUID.randomUUID()).name("saffron").build();
            when(recipeMapper.toEntity(request)).thenReturn(recipe);
            when(ingredientRepository.findByNameIgnoreCase("saffron")).thenReturn(Optional.empty());
            when(ingredientRepository.save(any())).thenReturn(savedIngredient);
            when(recipeRepository.save(any())).thenReturn(recipe);
            when(recipeMapper.toResponse(recipe)).thenReturn(response);

            recipeService.create(request);

            verify(ingredientRepository).save(any(Ingredient.class));
            assertThat(recipe.getIngredients()).hasSize(1);
        }

        @Test
        void withNullIngredients_savesWithoutIngredients() {
            request.setIngredients(null);
            when(recipeMapper.toEntity(request)).thenReturn(recipe);
            when(recipeRepository.save(any())).thenReturn(recipe);
            when(recipeMapper.toResponse(recipe)).thenReturn(response);

            recipeService.create(request);

            assertThat(recipe.getIngredients()).isEmpty();
            verify(ingredientRepository, never()).findByNameIgnoreCase(any());
        }

        @Test
        void withEmptyIngredients_savesWithoutIngredients() {
            request.setIngredients(List.of());
            when(recipeMapper.toEntity(request)).thenReturn(recipe);
            when(recipeRepository.save(any())).thenReturn(recipe);
            when(recipeMapper.toResponse(recipe)).thenReturn(response);

            recipeService.create(request);

            assertThat(recipe.getIngredients()).isEmpty();
            verify(ingredientRepository, never()).findByNameIgnoreCase(any());
        }

        @Test
        void ingredientName_trimmedBeforeCatalogLookup() {
            IngredientRequest ir = new IngredientRequest();
            ir.setName("  garlic  ");
            request.setIngredients(List.of(ir));

            Ingredient ingredient = Ingredient.builder().id(UUID.randomUUID()).name("garlic").build();
            when(recipeMapper.toEntity(request)).thenReturn(recipe);
            when(ingredientRepository.findByNameIgnoreCase("garlic")).thenReturn(Optional.of(ingredient));
            when(recipeRepository.save(any())).thenReturn(recipe);
            when(recipeMapper.toResponse(recipe)).thenReturn(response);

            recipeService.create(request);

            verify(ingredientRepository).findByNameIgnoreCase("garlic");
            verify(ingredientRepository, never()).save(any()); // existing entry reused, not created
        }

        @Test
        void ingredientName_trimmedBeforePersistingNew() {
            IngredientRequest ir = new IngredientRequest();
            ir.setName("  saffron  ");
            request.setIngredients(List.of(ir));

            Ingredient saved = Ingredient.builder().id(UUID.randomUUID()).name("saffron").build();
            when(recipeMapper.toEntity(request)).thenReturn(recipe);
            when(ingredientRepository.findByNameIgnoreCase("saffron")).thenReturn(Optional.empty());
            when(ingredientRepository.save(any())).thenReturn(saved);
            when(recipeRepository.save(any())).thenReturn(recipe);
            when(recipeMapper.toResponse(recipe)).thenReturn(response);

            recipeService.create(request);

            ArgumentCaptor<Ingredient> captor = ArgumentCaptor.forClass(Ingredient.class);
            verify(ingredientRepository).save(captor.capture());
            assertThat(captor.getValue().getName()).isEqualTo("saffron"); // no surrounding spaces
        }

        @Test
        void ingredientQuantityAndUnit_propagatedToJoinEntity() {
            IngredientRequest ir = new IngredientRequest();
            ir.setName("salt");
            ir.setQuantity("1");
            ir.setUnit("tsp");
            request.setIngredients(List.of(ir));

            Ingredient ingredient = Ingredient.builder().id(UUID.randomUUID()).name("salt").build();
            when(recipeMapper.toEntity(request)).thenReturn(recipe);
            when(ingredientRepository.findByNameIgnoreCase("salt")).thenReturn(Optional.of(ingredient));
            when(recipeRepository.save(any())).thenReturn(recipe);
            when(recipeMapper.toResponse(recipe)).thenReturn(response);

            recipeService.create(request);

            RecipeIngredient ri = recipe.getIngredients().get(0);
            assertThat(ri.getQuantity()).isEqualTo("1");
            assertThat(ri.getUnit()).isEqualTo("tsp");
        }

        @Test
        void ingredientWithNullQuantityAndUnit_joinEntityHasNulls() {
            IngredientRequest ir = new IngredientRequest();
            ir.setName("water");
            // quantity and unit left null
            request.setIngredients(List.of(ir));

            Ingredient ingredient = Ingredient.builder().id(UUID.randomUUID()).name("water").build();
            when(recipeMapper.toEntity(request)).thenReturn(recipe);
            when(ingredientRepository.findByNameIgnoreCase("water")).thenReturn(Optional.of(ingredient));
            when(recipeRepository.save(any())).thenReturn(recipe);
            when(recipeMapper.toResponse(recipe)).thenReturn(response);

            recipeService.create(request);

            RecipeIngredient ri = recipe.getIngredients().get(0);
            assertThat(ri.getQuantity()).isNull();
            assertThat(ri.getUnit()).isNull();
        }
    }

    // ── findById ──────────────────────────────────────────────────────────────

    @Nested
    class FindById {

        @Test
        void existingId_mapsAndReturnsResponse() {
            when(recipeRepository.findById(id)).thenReturn(Optional.of(recipe));
            when(recipeMapper.toResponse(recipe)).thenReturn(response);

            assertThat(recipeService.findById(id)).isEqualTo(response);
        }

        @Test
        void unknownId_throwsResourceNotFoundException() {
            when(recipeRepository.findById(id)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> recipeService.findById(id))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .hasMessageContaining(id.toString());
        }

        @Test
        void unknownId_neverCallsMapper() {
            when(recipeRepository.findById(id)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> recipeService.findById(id))
                    .isInstanceOf(ResourceNotFoundException.class);

            verify(recipeMapper, never()).toResponse(any());
        }
    }

    // ── update ────────────────────────────────────────────────────────────────

    @Nested
    class Update {

        @Test
        void existingId_callsUpdateEntityAndSaves() {
            when(recipeRepository.findById(id)).thenReturn(Optional.of(recipe));
            when(recipeRepository.save(recipe)).thenReturn(recipe);
            when(recipeMapper.toResponse(recipe)).thenReturn(response);

            recipeService.update(id, request);

            verify(recipeMapper).updateEntity(request, recipe);
            verify(recipeRepository).save(recipe);
            verify(ingredientRepository).deleteOrphaned();
        }

        @Test
        void existingId_clearsAndReplacesIngredients() {
            Ingredient oldIngredient = Ingredient.builder().id(UUID.randomUUID()).name("old").build();
            recipe.getIngredients().add(RecipeIngredient.builder()
                    .id(UUID.randomUUID())
                    .recipe(recipe).ingredient(oldIngredient).build());

            IngredientRequest newIr = new IngredientRequest();
            newIr.setName("new-ingredient");
            request.setIngredients(List.of(newIr));

            Ingredient newIngredient = Ingredient.builder().id(UUID.randomUUID()).name("new-ingredient").build();
            when(recipeRepository.findById(id)).thenReturn(Optional.of(recipe));
            when(ingredientRepository.findByNameIgnoreCase("new-ingredient")).thenReturn(Optional.of(newIngredient));
            when(recipeRepository.save(recipe)).thenReturn(recipe);
            when(recipeMapper.toResponse(recipe)).thenReturn(response);

            recipeService.update(id, request);

            assertThat(recipe.getIngredients()).hasSize(1);
            assertThat(recipe.getIngredients().get(0).getIngredient().getName()).isEqualTo("new-ingredient");
        }

        @Test
        void withNullIngredients_clearsExistingIngredients() {
            Ingredient ing = Ingredient.builder().id(UUID.randomUUID()).name("old").build();
            recipe.getIngredients().add(RecipeIngredient.builder()
                    .id(UUID.randomUUID())
                    .recipe(recipe).ingredient(ing).build());
            request.setIngredients(null);

            when(recipeRepository.findById(id)).thenReturn(Optional.of(recipe));
            when(recipeRepository.save(recipe)).thenReturn(recipe);
            when(recipeMapper.toResponse(recipe)).thenReturn(response);

            recipeService.update(id, request);

            assertThat(recipe.getIngredients()).isEmpty();
            verify(ingredientRepository, never()).findByNameIgnoreCase(any());
        }

        @Test
        void withEmptyIngredients_clearsExistingIngredients() {
            Ingredient ing = Ingredient.builder().id(UUID.randomUUID()).name("old").build();
            recipe.getIngredients().add(RecipeIngredient.builder()
                    .id(UUID.randomUUID())
                    .recipe(recipe).ingredient(ing).build());
            request.setIngredients(List.of());

            when(recipeRepository.findById(id)).thenReturn(Optional.of(recipe));
            when(recipeRepository.save(recipe)).thenReturn(recipe);
            when(recipeMapper.toResponse(recipe)).thenReturn(response);

            recipeService.update(id, request);

            assertThat(recipe.getIngredients()).isEmpty();
        }

        @Test
        void returnsResponseFromMapper() {
            when(recipeRepository.findById(id)).thenReturn(Optional.of(recipe));
            when(recipeRepository.save(recipe)).thenReturn(recipe);
            when(recipeMapper.toResponse(recipe)).thenReturn(response);

            assertThat(recipeService.update(id, request)).isSameAs(response);
        }

        @Test
        void unknownId_throwsResourceNotFoundAndNeverSaves() {
            when(recipeRepository.findById(id)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> recipeService.update(id, request))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .hasMessageContaining(id.toString());

            verify(recipeRepository, never()).save(any());
        }

        @Test
        void flushCalledAfterClear_beforeNewIngredientsAttached() {
            // flush() must run between clear() and attachIngredients() so that
            // orphanRemoval DELETEs reach the DB before new INSERTs on the same
            // (recipe_id, ingredient_id) pair — otherwise the unique constraint fires.
            when(recipeRepository.findById(id)).thenReturn(Optional.of(recipe));
            when(recipeRepository.save(recipe)).thenReturn(recipe);
            when(recipeMapper.toResponse(recipe)).thenReturn(response);

            recipeService.update(id, request);

            InOrder order = inOrder(recipeRepository);
            order.verify(recipeRepository).findById(id);
            order.verify(recipeRepository).flush();
            order.verify(recipeRepository).save(recipe);
        }

        @Test
        void deleteOrphaned_calledEvenWhenNewIngredientListIsEmpty() {
            request.setIngredients(List.of());
            when(recipeRepository.findById(id)).thenReturn(Optional.of(recipe));
            when(recipeRepository.save(recipe)).thenReturn(recipe);
            when(recipeMapper.toResponse(recipe)).thenReturn(response);

            recipeService.update(id, request);

            verify(ingredientRepository).deleteOrphaned();
        }

        @Test
        void deleteOrphaned_notCalledOnUnknownId() {
            when(recipeRepository.findById(id)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> recipeService.update(id, request))
                    .isInstanceOf(ResourceNotFoundException.class);

            verify(ingredientRepository, never()).deleteOrphaned();
        }
    }

    // ── delete ────────────────────────────────────────────────────────────────

    @Nested
    class Delete {

        @Test
        void existingId_deletesEntityAndPrunesOrphanedIngredients() {
            when(recipeRepository.findById(id)).thenReturn(Optional.of(recipe));

            recipeService.delete(id);

            verify(recipeRepository).delete(recipe);
            verify(ingredientRepository).deleteOrphaned();
        }

        @Test
        void unknownId_throwsResourceNotFoundWithoutDeletingOrPruning() {
            when(recipeRepository.findById(id)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> recipeService.delete(id))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .hasMessageContaining(id.toString());

            verify(recipeRepository, never()).delete(any(Recipe.class));
            verify(ingredientRepository, never()).deleteOrphaned();
        }
    }

    // ── search ────────────────────────────────────────────────────────────────

    @Nested
    class Search {

        @Test
        void delegatesToSpecificationExecutorAndMapsResults() {
            Pageable pageable = PageRequest.of(0, 10);
            Page<Recipe> repoPage = new PageImpl<>(List.of(recipe), pageable, 1);

            when(recipeRepository.findAll(any(Specification.class), eq(pageable))).thenReturn(repoPage);
            when(recipeMapper.toResponse(recipe)).thenReturn(response);

            Page<RecipeResponse> result = recipeService.search("", pageable);

            assertThat(result.getTotalElements()).isEqualTo(1);
            assertThat(result.getContent()).containsExactly(response);
        }

        @Test
        void emptyResult_returnsEmptyPage() {
            Pageable pageable = PageRequest.of(0, 10);
            when(recipeRepository.findAll(any(Specification.class), eq(pageable)))
                    .thenReturn(new PageImpl<>(List.of(), pageable, 0));

            Page<RecipeResponse> result = recipeService.search("", pageable);

            assertThat(result.isEmpty()).isTrue();
        }

        @Test
        void multipleResults_mapsEachToResponse() {
            UUID id2 = UUID.randomUUID();
            Recipe recipe2 = Recipe.builder().id(id2).title("Pizza").servings(4).ingredients(new ArrayList<>()).build();
            RecipeResponse response2 = RecipeResponse.builder().id(id2).title("Pizza").servings(4).ingredients(List.of()).build();

            Pageable pageable = PageRequest.of(0, 10);
            when(recipeRepository.findAll(any(Specification.class), eq(pageable)))
                    .thenReturn(new PageImpl<>(List.of(recipe, recipe2), pageable, 2));
            when(recipeMapper.toResponse(recipe)).thenReturn(response);
            when(recipeMapper.toResponse(recipe2)).thenReturn(response2);

            Page<RecipeResponse> result = recipeService.search("", pageable);

            assertThat(result.getContent()).containsExactly(response, response2);
            verify(recipeMapper, times(2)).toResponse(any());
        }

        @Test
        void nullFilter_treatedAsEmpty_returnsAllRecipes() {
            Pageable pageable = PageRequest.of(0, 10);
            when(recipeRepository.findAll(any(Specification.class), eq(pageable)))
                    .thenReturn(new PageImpl<>(List.of(recipe), pageable, 1));
            when(recipeMapper.toResponse(recipe)).thenReturn(response);

            recipeService.search(null, pageable);

            verify(recipeRepository).findAll(any(Specification.class), eq(pageable));
        }

        @Test
        void blankFilter_treatedAsEmpty_returnsAllRecipes() {
            Pageable pageable = PageRequest.of(0, 10);
            when(recipeRepository.findAll(any(Specification.class), eq(pageable)))
                    .thenReturn(new PageImpl<>(List.of(), pageable, 0));

            recipeService.search("   ", pageable);

            verify(recipeRepository).findAll(any(Specification.class), eq(pageable));
        }

        @Test
        void preservesPageMetadata() {
            Pageable pageable = PageRequest.of(1, 5);
            when(recipeRepository.findAll(any(Specification.class), eq(pageable)))
                    .thenReturn(new PageImpl<>(List.of(recipe), pageable, 11));
            when(recipeMapper.toResponse(recipe)).thenReturn(response);

            Page<RecipeResponse> result = recipeService.search("", pageable);

            assertThat(result.getTotalElements()).isEqualTo(11);
            assertThat(result.getTotalPages()).isEqualTo(3);
            assertThat(result.getNumber()).isEqualTo(1);
        }
    }
}
