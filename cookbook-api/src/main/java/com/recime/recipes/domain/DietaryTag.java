package com.recime.recipes.domain;

/**
 * Dietary classification tags for a recipe.
 * Stored as strings in recipe_dietary_tags join table.
 * New categories can be added here without schema changes.
 */
public enum DietaryTag {
    VEGETARIAN,
    VEGAN,
    PESCATARIAN,
    GLUTEN_FREE,
    DAIRY_FREE,
    NUT_FREE,
    HALAL,
    KOSHER
}
