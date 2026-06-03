import { useMutation, useQueryClient } from '@tanstack/react-query'
import { updateRecipe } from '../api/cookbookApi'
import type { RecipeFormData } from '../types'

export const useUpdateRecipe = (id: string | undefined) => {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: (payload: RecipeFormData) => updateRecipe(id!, payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['recipes'] })
      queryClient.invalidateQueries({ queryKey: ['recipe', id] })
    },
  })
}
