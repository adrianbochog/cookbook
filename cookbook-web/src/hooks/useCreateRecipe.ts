import { useMutation, useQueryClient } from '@tanstack/react-query'
import { createRecipe } from '../api/cookbookApi'
import type { RecipeFormData } from '../types'

export const useCreateRecipe = () => {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: (payload: RecipeFormData) => createRecipe(payload),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['recipes'] }),
  })
}
