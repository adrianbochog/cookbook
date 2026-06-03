import { Link } from 'react-router-dom'
import { motion } from 'framer-motion'
import type { Recipe } from '../types'

interface Props {
  recipe: Recipe
}

const RecipeCard = ({ recipe }: Props) => (
  <motion.div
    whileHover={{ y: -4, transition: { duration: 0.2, ease: 'easeOut' } }}
    whileTap={{ scale: 0.98 }}
    className="h-full"
  >
    <Link
      to={`/recipes/${recipe.id}`}
      className="flex flex-col h-full bg-white border border-stone-200 rounded-xl p-5 no-underline text-stone-900 shadow-sm hover:shadow-md transition-shadow duration-300 cursor-pointer"
    >
      <h3 className="text-base font-semibold mb-1.5 leading-snug">{recipe.title}</h3>

      {recipe.description && (
        <p className="text-sm text-stone-500 mb-3 line-clamp-2 flex-1">{recipe.description}</p>
      )}

      <div className="flex gap-3 text-xs text-stone-400 mb-3">
        <span>🍽 {recipe.servings} serving{recipe.servings !== 1 ? 's' : ''}</span>
        {recipe.ingredients.length > 0 && (
          <span>{recipe.ingredients.length} ingredient{recipe.ingredients.length !== 1 ? 's' : ''}</span>
        )}
      </div>

      {recipe.dietaryTags.length > 0 && (
        <div className="flex flex-wrap gap-1.5 mt-auto">
          {recipe.dietaryTags.map(tag => (
            <span key={tag} className="px-2 py-0.5 rounded-full bg-orange-50 text-orange-600 text-xs font-semibold capitalize">
              {tag.replace(/_/g, ' ')}
            </span>
          ))}
        </div>
      )}
    </Link>
  </motion.div>
)

export default RecipeCard
