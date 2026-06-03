import type { Recipe, PageResponse } from '../types'

const BASE = '/api/recipes'

async function request<T>(url: string, options: RequestInit = {}): Promise<T> {
  const res = await fetch(url, options)
  if (!res.ok) {
    const error = await res.json().catch(() => ({ message: res.statusText }))
    throw new Error((error as { message?: string }).message || 'Request failed')
  }
  return res.status === 204 ? (null as T) : (res.json() as Promise<T>)
}

export function searchRecipes(
  filter = '',
  page = 0,
  size = 12,
): Promise<PageResponse<Recipe>> {
  const params = new URLSearchParams({
    page: String(page),
    size: String(size),
    sort: 'createdAt,desc',
  })
  if (filter) params.set('filter', filter)
  return request<PageResponse<Recipe>>(`${BASE}/search?${params}`)
}

export const getRecipe = (id: string): Promise<Recipe> =>
  request<Recipe>(`${BASE}/${id}`)

export const createRecipe = (data: unknown): Promise<Recipe> =>
  request<Recipe>(BASE, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(data),
  })

export const updateRecipe = (id: string, data: unknown): Promise<Recipe> =>
  request<Recipe>(`${BASE}/${id}`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(data),
  })

export const deleteRecipe = (id: string): Promise<null> =>
  request<null>(`${BASE}/${id}`, { method: 'DELETE' })
