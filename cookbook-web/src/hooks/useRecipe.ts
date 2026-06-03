import { useQuery } from '@tanstack/react-query'
import { getRecipe } from '../api/cookbookApi'

export const useRecipe = (id: string | undefined) =>
  useQuery({
    queryKey: ['recipe', id],
    queryFn: () => getRecipe(id!),
    enabled: Boolean(id),
  })
