package com.recime.recipes.service;

import com.recime.recipes.dto.RecipeRequest;
import com.recime.recipes.dto.RecipeResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface RecipeService {

    RecipeResponse create(RecipeRequest request);

    RecipeResponse findById(UUID id);

    RecipeResponse update(UUID id, RecipeRequest request);

    void delete(UUID id);

    /**
     * Search recipes using an RSQL filter string.
     * Examples:
     *   title==*pasta*
     *   dietaryTags=in=(VEGAN,GLUTEN_FREE);servings=le=4
     *   ingredients.ingredient.name==*garlic*
     *
     * @param filter RSQL expression; empty string returns all recipes
     * @param pageable pagination and sorting parameters
     */
    Page<RecipeResponse> search(String filter, Pageable pageable);
}
