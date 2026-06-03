import { useParams, useNavigate, Link } from 'react-router-dom'
import { motion } from 'framer-motion'
import { useRecipe } from '../hooks/useRecipe'
import { useDeleteRecipe } from '../hooks/useDeleteRecipe'
import PageTransition from '../components/PageTransition'

const RecipeDetailPage = () => {
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()

  const { data: recipe, isLoading, error } = useRecipe(id)
  const deleteMutation = useDeleteRecipe(id)

  const handleDelete = () => {
    if (!recipe || !window.confirm(`Delete "${recipe.title}"?`)) return
    deleteMutation.mutate(undefined, { onSuccess: () => navigate('/recipes') })
  }

  if (isLoading) return <p className="text-center py-12 text-stone-400">Loading…</p>
  if (error) return <p className="text-center py-12 text-red-500 text-sm">Error: {(error as Error).message}</p>
  if (!recipe) return null

  return (
    <PageTransition>
      <div className="max-w-2xl">
        {/* Header */}
        <div className="flex items-center justify-between mb-6">
          <Link to="/recipes" className="text-sm text-stone-400 hover:text-stone-600 no-underline transition-colors">
            ← All Recipes
          </Link>
          <div className="flex gap-2">
            <motion.div whileHover={{ scale: 1.03 }} whileTap={{ scale: 0.97 }}>
              <Link
                to={`/recipes/${recipe.id}/edit`}
                className="inline-flex items-center px-3 py-1.5 rounded-lg border border-stone-200 bg-white text-sm font-medium no-underline text-stone-700 hover:bg-stone-50 transition-colors"
              >
                Edit
              </Link>
            </motion.div>
            <motion.button
              whileHover={{ scale: 1.03 }}
              whileTap={{ scale: 0.97 }}
              onClick={handleDelete}
              disabled={deleteMutation.isPending}
              className="inline-flex items-center px-3 py-1.5 rounded-lg bg-red-600 text-white text-sm font-medium hover:bg-red-700 disabled:opacity-50 transition-colors"
            >
              {deleteMutation.isPending ? 'Deleting…' : 'Delete'}
            </motion.button>
          </div>
        </div>

        <h1 className="font-bold tracking-tight mb-3" style={{ fontSize: 'clamp(1.75rem, 4vw, 2.5rem)' }}>
          {recipe.title}
        </h1>

        {recipe.description && (
          <p className="text-stone-500 text-base mb-4 leading-relaxed">{recipe.description}</p>
        )}

        <div className="flex flex-wrap items-center gap-2 mb-8 pb-6 border-b border-stone-100">
          <span className="text-sm text-stone-400">
            🍽 {recipe.servings} serving{recipe.servings !== 1 ? 's' : ''}
          </span>
          {recipe.dietaryTags.map(tag => (
            <span key={tag} className="px-2.5 py-0.5 rounded-full bg-orange-50 text-orange-600 text-xs font-semibold capitalize">
              {tag.replace(/_/g, ' ')}
            </span>
          ))}
        </div>

        {recipe.ingredients.length > 0 && (
          <section className="mb-8">
            <h2 className="text-base font-semibold mb-3">Ingredients</h2>
            <ul className="flex flex-col gap-1.5 list-none p-0 m-0">
              {recipe.ingredients.map((ing, i) => (
                <motion.li
                  key={ing.ingredientId}
                  initial={{ opacity: 0, x: -8 }}
                  animate={{ opacity: 1, x: 0 }}
                  transition={{ delay: i * 0.04, duration: 0.3 }}
                  className="px-3 py-2 bg-stone-50 rounded-lg text-sm text-stone-700"
                >
                  {[ing.quantity, ing.unit, ing.name].filter(Boolean).join(' ')}
                </motion.li>
              ))}
            </ul>
          </section>
        )}

        {recipe.instructions && (
          <section>
            <h2 className="text-base font-semibold mb-3">Instructions</h2>
            <p className="whitespace-pre-wrap leading-relaxed text-sm text-stone-600">{recipe.instructions}</p>
          </section>
        )}
      </div>
    </PageTransition>
  )
}

export default RecipeDetailPage
