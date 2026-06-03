package com.recime.recipes.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class IngredientRequest {

    @NotBlank(message = "Ingredient name is required")
    private String name;

    private String quantity;

    private String unit;
}
