package com.recime.recipes.controller;

import com.recime.recipes.dto.RecipeRequest;
import com.recime.recipes.dto.RecipeResponse;
import com.recime.recipes.service.RecipeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/recipes")
@RequiredArgsConstructor
@Tag(name = "Recipes", description = "Manage cooking recipes")
public class RecipeController {

    private final RecipeService recipeService;

    @Operation(summary = "Create a recipe")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Recipe created"),
            @ApiResponse(responseCode = "400", description = "Invalid request body")
    })
    @PostMapping
    public ResponseEntity<RecipeResponse> create(@Valid @RequestBody RecipeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(recipeService.create(request));
    }

    @Operation(summary = "Get a recipe by ID")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Recipe found"),
            @ApiResponse(responseCode = "404", description = "Recipe not found")
    })
    @GetMapping("/{id}")
    public ResponseEntity<RecipeResponse> findById(@PathVariable UUID id) {
        return ResponseEntity.ok(recipeService.findById(id));
    }

    @Operation(summary = "Replace a recipe (full update)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Recipe updated"),
            @ApiResponse(responseCode = "400", description = "Invalid request body"),
            @ApiResponse(responseCode = "404", description = "Recipe not found")
    })
    @PutMapping("/{id}")
    public ResponseEntity<RecipeResponse> update(
            @PathVariable UUID id,
            @Valid @RequestBody RecipeRequest request) {
        return ResponseEntity.ok(recipeService.update(id, request));
    }

    @Operation(summary = "Delete a recipe")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Recipe deleted"),
            @ApiResponse(responseCode = "404", description = "Recipe not found")
    })
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        recipeService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(
        summary = "Search recipes with an RSQL filter",
        description = """
            Accepts an RSQL expression via the `filter` parameter. Predicates are AND-combined with `;` \
            and OR-combined with `,`. Wildcards use `*`. Examples:
            - `title==*pasta*`
            - `dietaryTags=in=(VEGAN,GLUTEN_FREE);servings=le=4`
            - `ingredients.ingredient.name==*garlic*`
            - `title==*chicken*,title==*tofu*`
            Omit `filter` (or leave it blank) to return all recipes. Supports pagination via `page`, `size`, and `sort`.
            """)
    @GetMapping("/search")
    public ResponseEntity<Page<RecipeResponse>> search(
            @Parameter(description = "RSQL filter expression")
            @RequestParam(required = false, defaultValue = "") String filter,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {

        return ResponseEntity.ok(recipeService.search(filter, pageable));
    }
}
