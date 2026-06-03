package com.recime.recipes.dto;

import com.recime.recipes.domain.DietaryTag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Data
public class RecipeRequest {

    @NotBlank(message = "Title is required")
    @Size(max = 255, message = "Title must not exceed 255 characters")
    private String title;

    @Size(max = 2000, message = "Description must not exceed 2000 characters")
    private String description;

    @NotNull(message = "Servings is required")
    @Min(value = 1, message = "Servings must be at least 1")
    private Integer servings;

    private String instructions;

    // Default to empty set so an absent field in JSON clears tags rather than setting them null.
    // MapStruct's updateEntity() calls setDietaryTags(null) when the source is null, which
    // would propagate null into the response. An empty set is the correct "no tags" sentinel.
    private Set<DietaryTag> dietaryTags = new HashSet<>();

    @Valid
    private List<IngredientRequest> ingredients;
}
