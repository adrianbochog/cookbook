import { useQuery } from '@tanstack/react-query'
import { searchRecipes } from '../api/cookbookApi'

export const useRecipes = (filter: string, page: number) =>
  useQuery({
    queryKey: ['recipes', filter, page],
    queryFn: () => searchRecipes(filter, page),
  })
