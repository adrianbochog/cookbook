package com.recime.recipes.dto;

import com.recime.recipes.domain.DietaryTag;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Data
@Builder
public class RecipeResponse {
    private UUID id;
    private String title;
    private String description;
    private int servings;
    private String instructions;
    private Set<DietaryTag> dietaryTags;
    private List<IngredientResponse> ingredients;
    private Instant createdAt;
    private Instant updatedAt;
}
