package com.recime.recipes.domain;

import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;
import java.util.*;

@Entity
@Table(name = "recipes")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Recipe {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(updatable = false, nullable = false)
    private UUID id;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false)
    private int servings;

    @Column(columnDefinition = "TEXT")
    private String instructions;

    /**
     * Dietary tags as an @ElementCollection rather than a boolean flag.
     * Allows a recipe to carry multiple dietary attributes (e.g. VEGAN + GLUTEN_FREE)
     * and supports new categories without schema changes — just add a new enum value.
     */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(
            name = "recipe_dietary_tags",
            joinColumns = @JoinColumn(name = "recipe_id")
    )
    @Column(name = "tag")
    @Enumerated(EnumType.STRING)
    @Builder.Default
    private Set<DietaryTag> dietaryTags = new HashSet<>();

    @OneToMany(mappedBy = "recipe", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<RecipeIngredient> ingredients = new ArrayList<>();

    @CreatedDate
    @Column(updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;
}
