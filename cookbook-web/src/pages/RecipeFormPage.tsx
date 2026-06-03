import { useState, useEffect } from 'react'
import { useParams, useNavigate } from 'react-router-dom'
import { motion } from 'framer-motion'
import { useRecipe } from '../hooks/useRecipe'
import { useCreateRecipe } from '../hooks/useCreateRecipe'
import { useUpdateRecipe } from '../hooks/useUpdateRecipe'
import PageTransition from '../components/PageTransition'
import type { DietaryTag, RecipeFormData, IngredientForm } from '../types'

const DIETARY_TAGS: DietaryTag[] = [
  'VEGETARIAN', 'VEGAN', 'PESCATARIAN',
  'GLUTEN_FREE', 'DAIRY_FREE', 'NUT_FREE', 'HALAL', 'KOSHER',
]

const emptyForm: RecipeFormData = {
  title: '', description: '', servings: 1,
  instructions: '', dietaryTags: [], ingredients: [],
}

const inputCls = 'w-full px-3 py-2 border border-stone-200 rounded-lg text-sm focus:outline-none focus:border-orange-400 transition-colors bg-white'
const labelCls = 'text-sm font-semibold text-stone-700'

const RecipeFormPage = () => {
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const isEdit = Boolean(id)

  const [form, setForm] = useState<RecipeFormData>(emptyForm)

  const { data: existing, isLoading } = useRecipe(isEdit ? id : undefined)
  const createMutation = useCreateRecipe()
  const updateMutation = useUpdateRecipe(id)
  const mutation = isEdit ? updateMutation : createMutation

  useEffect(() => {
    if (!existing) return
    setForm({
      title: existing.title,
      description: existing.description ?? '',
      servings: existing.servings,
      instructions: existing.instructions ?? '',
      dietaryTags: existing.dietaryTags,
      ingredients: existing.ingredients.map(({ name, quantity, unit }) => ({
        name, quantity: quantity ?? '', unit: unit ?? '',
      })),
    })
  }, [existing])

  const setField = (field: keyof RecipeFormData) =>
    (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) =>
      setForm(f => ({ ...f, [field]: e.target.value }))

  const toggleTag = (tag: DietaryTag) =>
    setForm(f => ({
      ...f,
      dietaryTags: f.dietaryTags.includes(tag)
        ? f.dietaryTags.filter(t => t !== tag)
        : [...f.dietaryTags, tag],
    }))

  const addIngredient = () =>
    setForm(f => ({ ...f, ingredients: [...f.ingredients, { name: '', quantity: '', unit: '' }] }))

  const removeIngredient = (idx: number) =>
    setForm(f => ({ ...f, ingredients: f.ingredients.filter((_, i) => i !== idx) }))

  const updateIngredient = (idx: number, field: keyof IngredientForm) =>
    (e: React.ChangeEvent<HTMLInputElement>) =>
      setForm(f => ({
        ...f,
        ingredients: f.ingredients.map((ing, i) => i === idx ? { ...ing, [field]: e.target.value } : ing),
      }))

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault()
    mutation.mutate(
      { ...form, servings: Number(form.servings), ingredients: form.ingredients.filter(i => i.name.trim()) },
      { onSuccess: (saved) => navigate(`/recipes/${saved.id}`) },
    )
  }

  if (isLoading) return <p className="text-center py-12 text-stone-400">Loading…</p>

  return (
    <PageTransition>
      <div className="max-w-xl">
        <h1 className="font-bold tracking-tight mb-6" style={{ fontSize: 'clamp(1.5rem, 3.5vw, 2rem)' }}>
          {isEdit ? 'Edit Recipe' : 'New Recipe'}
        </h1>

        {mutation.error && (
          <motion.p
            initial={{ opacity: 0, y: -8 }}
            animate={{ opacity: 1, y: 0 }}
            className="mb-4 px-3 py-2 bg-red-50 border border-red-200 rounded-lg text-sm text-red-600"
          >
            {(mutation.error as Error).message}
          </motion.p>
        )}

        <form onSubmit={handleSubmit} className="flex flex-col gap-5">
          <div className="flex flex-col gap-1.5">
            <label className={labelCls}>Title *</label>
            <input value={form.title} onChange={setField('title')} required placeholder="e.g. Spaghetti Carbonara" className={inputCls} />
          </div>

          <div className="flex flex-col gap-1.5">
            <label className={labelCls}>Description</label>
            <textarea value={form.description} onChange={setField('description')} rows={3} placeholder="A short description…" className={inputCls} />
          </div>

          <div className="flex flex-col gap-1.5 max-w-[140px]">
            <label className={labelCls}>Servings *</label>
            <input type="number" min="1" value={form.servings} onChange={setField('servings')} required className={inputCls} />
          </div>

          <div className="flex flex-col gap-1.5">
            <label className={labelCls}>Dietary Tags</label>
            <div className="flex flex-wrap gap-2">
              {DIETARY_TAGS.map(tag => (
                <motion.button
                  key={tag}
                  type="button"
                  whileHover={{ scale: 1.04 }}
                  whileTap={{ scale: 0.96 }}
                  onClick={() => toggleTag(tag)}
                  className={`px-3 py-1 rounded-full border text-xs font-medium capitalize transition-all cursor-pointer ${
                    form.dietaryTags.includes(tag)
                      ? 'bg-orange-600 border-orange-600 text-white'
                      : 'bg-white border-stone-200 text-stone-500 hover:border-orange-400 hover:text-orange-600'
                  }`}
                >
                  {tag.replace(/_/g, ' ').toLowerCase()}
                </motion.button>
              ))}
            </div>
          </div>

          <div className="flex flex-col gap-1.5">
            <label className={labelCls}>Ingredients</label>
            <div className="flex flex-col gap-2 mb-2">
              {form.ingredients.map((ing, idx) => (
                <motion.div
                  key={idx}
                  initial={{ opacity: 0, x: -8 }}
                  animate={{ opacity: 1, x: 0 }}
                  exit={{ opacity: 0, x: 8 }}
                  className="grid grid-cols-[1fr_72px_72px_auto] gap-2 items-center"
                >
                  <input placeholder="Name *" value={ing.name} onChange={updateIngredient(idx, 'name')} className={inputCls} />
                  <input placeholder="Qty" value={ing.quantity} onChange={updateIngredient(idx, 'quantity')} className={inputCls} />
                  <input placeholder="Unit" value={ing.unit} onChange={updateIngredient(idx, 'unit')} className={inputCls} />
                  <motion.button
                    type="button"
                    whileHover={{ scale: 1.1 }}
                    whileTap={{ scale: 0.9 }}
                    onClick={() => removeIngredient(idx)}
                    aria-label="Remove"
                    className="px-2 py-2 rounded-lg bg-red-600 text-white text-xs hover:bg-red-700 transition-colors"
                  >✕</motion.button>
                </motion.div>
              ))}
            </div>
            <motion.button
              type="button"
              whileHover={{ scale: 1.02 }}
              whileTap={{ scale: 0.98 }}
              onClick={addIngredient}
              className="w-fit px-3 py-1.5 rounded-lg border border-stone-200 bg-stone-50 text-sm text-stone-600 hover:bg-stone-100 transition-colors"
            >
              + Add Ingredient
            </motion.button>
          </div>

          <div className="flex flex-col gap-1.5">
            <label className={labelCls}>Instructions</label>
            <textarea value={form.instructions} onChange={setField('instructions')} rows={8} placeholder="Step-by-step instructions…" className={inputCls} />
          </div>

          <div className="flex justify-end gap-2 pt-4 border-t border-stone-100">
            <motion.button
              type="button"
              whileHover={{ scale: 1.02 }}
              whileTap={{ scale: 0.98 }}
              onClick={() => navigate(-1)}
              className="px-4 py-2 rounded-lg border border-stone-200 bg-white text-sm font-medium text-stone-700 hover:bg-stone-50 transition-colors"
            >
              Cancel
            </motion.button>
            <motion.button
              type="submit"
              whileHover={{ scale: 1.02 }}
              whileTap={{ scale: 0.98 }}
              disabled={mutation.isPending}
              className="px-4 py-2 rounded-lg bg-orange-600 text-white text-sm font-medium hover:bg-orange-700 disabled:opacity-50 transition-colors"
            >
              {mutation.isPending ? 'Saving…' : isEdit ? 'Update Recipe' : 'Create Recipe'}
            </motion.button>
          </div>
        </form>
      </div>
    </PageTransition>
  )
}

export default RecipeFormPage
