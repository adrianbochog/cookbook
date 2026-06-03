package com.recime.recipes.dto;

import lombok.Builder;
import lombok.Data;

import java.util.UUID;

@Data
@Builder
public class IngredientResponse {
    private UUID ingredientId;
    private String name;
    private String quantity;
    private String unit;
}
