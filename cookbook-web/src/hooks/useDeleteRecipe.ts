import { useMutation, useQueryClient } from '@tanstack/react-query'
import { deleteRecipe } from '../api/cookbookApi'

export const useDeleteRecipe = (id: string | undefined) => {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: () => deleteRecipe(id!),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['recipes'] })
      queryClient.removeQueries({ queryKey: ['recipe', id] })
    },
  })
}
