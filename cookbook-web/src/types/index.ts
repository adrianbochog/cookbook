export type DietaryTag =
  | 'VEGETARIAN'
  | 'VEGAN'
  | 'PESCATARIAN'
  | 'GLUTEN_FREE'
  | 'DAIRY_FREE'
  | 'NUT_FREE'
  | 'HALAL'
  | 'KOSHER'

export interface Ingredient {
  ingredientId: string
  name: string
  quantity?: string
  unit?: string
}

export interface Recipe {
  id: string
  title: string
  description?: string
  servings: number
  instructions?: string
  dietaryTags: DietaryTag[]
  ingredients: Ingredient[]
  createdAt: string
  updatedAt: string
}

export interface PageResponse<T> {
  content: T[]
  totalElements: number
  totalPages: number
  number: number
  size: number
}

// ── RSQL query builder types ──────────────────────────────────────────────

export type FilterField = 'title' | 'description' | 'instructions' | 'servings' | 'dietaryTags' | 'ingredient'
export type FilterLogic = 'AND' | 'OR'

export interface FilterRow {
  id: string
  field: FilterField
  operator: string
  value: string
}

export interface IngredientForm {
  name: string
  quantity: string
  unit: string
}

export interface RecipeFormData {
  title: string
  description: string
  servings: number
  instructions: string
  dietaryTags: DietaryTag[]
  ingredients: IngredientForm[]
}
