package com.recime.recipes.mapper;

import com.recime.recipes.domain.Recipe;
import com.recime.recipes.domain.RecipeIngredient;
import com.recime.recipes.dto.IngredientResponse;
import com.recime.recipes.dto.RecipeRequest;
import com.recime.recipes.dto.RecipeResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

@Mapper(componentModel = "spring")
public interface RecipeMapper {

    // RecipeRequest → Recipe
    // id, createdAt, updatedAt are DB-managed; ingredients wired separately (back-reference)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "ingredients", ignore = true)
    Recipe toEntity(RecipeRequest request);

    // Applies request fields onto an existing Recipe (used in update)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "ingredients", ignore = true)
    void updateEntity(RecipeRequest request, @MappingTarget Recipe recipe);

    // Recipe → RecipeResponse (MapStruct picks up toIngredientResponse for the list)
    RecipeResponse toResponse(Recipe recipe);

    /**
     * Maps a RecipeIngredient join entity → IngredientResponse.
     * Name is sourced from the nested Ingredient catalog entity.
     */
    @Mapping(target = "ingredientId", source = "ingredient.id")
    @Mapping(target = "name",         source = "ingredient.name")
    @Mapping(target = "quantity",     source = "quantity")
    @Mapping(target = "unit",         source = "unit")
    IngredientResponse toIngredientResponse(RecipeIngredient recipeIngredient);
}
