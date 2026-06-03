package com.recime.recipes.service;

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
import com.recime.recipes.exception.InvalidFilterException;
import io.github.perplexhub.rsql.RSQLJPASupport;
import org.springframework.data.jpa.domain.Specification;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class RecipeServiceImpl implements RecipeService {

    private final RecipeRepository recipeRepository;
    private final IngredientRepository ingredientRepository;
    private final RecipeMapper recipeMapper;

    /**
     * Creates a new recipe with its associated ingredients.
     *
     * @param request the recipe creation request
     * @return the persisted recipe as a response DTO
     */
    @Override
    public RecipeResponse create(RecipeRequest request) {
        Recipe recipe = recipeMapper.toEntity(request);
        attachIngredients(recipe, request);
        return recipeMapper.toResponse(recipeRepository.save(recipe));
    }

    /**
     * Retrieves a single recipe by its unique identifier.
     *
     * @param id the recipe UUID
     * @return the recipe response DTO
     * @throws ResourceNotFoundException if no recipe exists with the given id
     */
    @Override
    @Transactional(readOnly = true)
    public RecipeResponse findById(UUID id) {
        return recipeRepository.findById(id)
                .map(recipeMapper::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Recipe not found with id: " + id));
    }

    /**
     * Fully replaces an existing recipe. All fields are overwritten; ingredients
     * are cleared and re-populated from the request.
     *
     * @param id      the UUID of the recipe to update
     * @param request the replacement data
     * @return the updated recipe response DTO
     * @throws ResourceNotFoundException if no recipe exists with the given id
     */
    @Override
    public RecipeResponse update(UUID id, RecipeRequest request) {
        Recipe recipe = recipeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Recipe not found with id: " + id));

        recipeMapper.updateEntity(request, recipe);
        recipe.getIngredients().clear();
        // Flush the orphanRemoval DELETEs to the DB before attaching new ingredients.
        // Without this, Hibernate's default flush order (INSERT before DELETE) causes a
        // unique-constraint violation when the same ingredient is re-used in the updated list.
        recipeRepository.flush();
        attachIngredients(recipe, request);

        RecipeResponse response = recipeMapper.toResponse(recipeRepository.save(recipe));
        ingredientRepository.deleteOrphaned();
        return response;
    }

    /**
     * Deletes a recipe by id. Uses a single {@code findById} call to both verify
     * existence and obtain the managed entity, avoiding the TOCTOU race condition
     * of a separate {@code existsById} check.
     *
     * @param id the UUID of the recipe to delete
     * @throws ResourceNotFoundException if no recipe exists with the given id
     */
    @Override
    public void delete(UUID id) {
        Recipe recipe = recipeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Recipe not found with id: " + id));
        recipeRepository.delete(recipe);
        ingredientRepository.deleteOrphaned();
    }

    /**
     * Searches recipes using optional filter criteria with pagination support.
     * All provided filters are AND-combined.
     *
     * @param criteria optional search filters (tags, servings, ingredients, instructions keyword)
     * @param pageable pagination and sorting parameters
     * @return a page of matching recipe response DTOs
     */
    @Override
    @Transactional(readOnly = true)
    public Page<RecipeResponse> search(String filter, Pageable pageable) {
        Specification<Recipe> spec = (filter == null || filter.isBlank())
                ? Specification.where(null)
                : RSQLJPASupport.toSpecification(filter);
        try {
            return recipeRepository.findAll(spec, pageable).map(recipeMapper::toResponse);
        } catch (RuntimeException e) {
            // The RSQL library may throw RSQLException, RSQLParserException (checked, wrapped
            // in RuntimeException), or IllegalArgumentException for unknown field names.
            // Normalise all of them into InvalidFilterException so the handler returns 400.
            throw new InvalidFilterException(filter, e);
        }
    }

    /**
     * For each ingredient in the request, find the canonical Ingredient by name
     * (case-insensitive) or create it if it doesn't exist, then wire it into a
     * RecipeIngredient join entity that carries quantity and unit.
     */
    private void attachIngredients(Recipe recipe, RecipeRequest request) {
        if (request.getIngredients() == null) return;
        List<RecipeIngredient> lines = request.getIngredients().stream()
                .map(req -> {
                    Ingredient ingredient = resolveIngredient(req);
                    return RecipeIngredient.builder()
                            .recipe(recipe)
                            .ingredient(ingredient)
                            .quantity(req.getQuantity())
                            .unit(req.getUnit())
                            .build();
                })
                .toList();
        recipe.getIngredients().addAll(lines);
    }

    /**
     * Finds an Ingredient by name (case-insensitive) or persists a new one.
     * This keeps the ingredient catalog normalised — "garlic" is stored once
     * regardless of how many recipes use it.
     */
    private Ingredient resolveIngredient(IngredientRequest req) {
        return ingredientRepository
                .findByNameIgnoreCase(req.getName().trim())
                .orElseGet(() -> ingredientRepository.save(
                        Ingredient.builder().name(req.getName().trim()).build()));
    }
}
