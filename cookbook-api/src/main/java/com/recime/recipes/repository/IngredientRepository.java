package com.recime.recipes.repository;

import com.recime.recipes.domain.Ingredient;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface IngredientRepository extends JpaRepository<Ingredient, UUID> {

    Optional<Ingredient> findByNameIgnoreCase(String name);

    /**
     * Deletes every Ingredient that is no longer referenced by any RecipeIngredient.
     *
     * {@code flushAutomatically = true} ensures pending RecipeIngredient deletions
     * are flushed to the DB before this DELETE runs, so the NOT EXISTS subquery
     * sees the current state and doesn't retain just-orphaned rows.
     *
     * {@code clearAutomatically = true} evicts the persistence context afterwards
     * so stale Ingredient references don't linger in the first-level cache.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM Ingredient i WHERE NOT EXISTS " +
           "(SELECT 1 FROM RecipeIngredient ri WHERE ri.ingredient = i)")
    void deleteOrphaned();
}

