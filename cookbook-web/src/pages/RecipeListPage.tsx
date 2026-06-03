import { useState } from 'react'
import { motion, useReducedMotion } from 'framer-motion'
import { useRecipes } from '../hooks/useRecipes'
import RecipeCard from '../components/RecipeCard'
import RecipeCardSkeleton from '../components/RecipeCardSkeleton'
import SearchFilters from '../components/SearchFilters'
import Pagination from '../components/Pagination'
import PageTransition from '../components/PageTransition'
const SKELETON_COUNT = 8

const gridVariants = {
  hidden: {},
  show: { transition: { staggerChildren: 0.06 } },
}

const cardVariants = {
  hidden: { opacity: 0, y: 20 },
  show: { opacity: 1, y: 0, transition: { duration: 0.4, ease: [0.25, 0.46, 0.45, 0.94] } },
}

const RecipeListPage = () => {
  const [filter, setFilter] = useState('')
  const [page, setPage] = useState(0)
  const reduced = useReducedMotion()

  const { data, isLoading, isFetching, error } = useRecipes(filter, page)

  const handleSearch = (newFilter: string) => {
    setFilter(newFilter)
    setPage(0)
  }

  const showSkeleton = isLoading || isFetching

  return (
    <PageTransition>
      <h1 className="text-2xl font-bold tracking-tight mb-5">Recipes</h1>
      <SearchFilters onSearch={handleSearch} />

      {error && (
        <p className="text-center py-8 text-red-500 text-sm">Error: {(error as Error).message}</p>
      )}

      {data && (
        <p className="text-sm text-stone-400 mb-4">
          {isFetching ? 'Searching…' : `${data.totalElements} recipe${data.totalElements !== 1 ? 's' : ''} found`}
        </p>
      )}

      {showSkeleton ? (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
          {Array.from({ length: SKELETON_COUNT }).map((_, i) => <RecipeCardSkeleton key={i} />)}
        </div>
      ) : (
        <motion.div
          key={`${filter}-${page}`}
          variants={reduced ? undefined : gridVariants}
          initial={reduced ? false : 'hidden'}
          animate={reduced ? false : 'show'}
          className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4"
        >
          {data?.content.map(r => (
            <motion.div key={r.id} variants={reduced ? undefined : cardVariants}>
              <RecipeCard recipe={r} />
            </motion.div>
          ))}
        </motion.div>
      )}

      {!showSkeleton && data?.content.length === 0 && (
        <div className="text-center py-16 text-stone-400">
          <p className="text-base">No recipes match your filters.</p>
          <p className="text-sm mt-1 opacity-70">Try adjusting or clearing your search.</p>
        </div>
      )}

      {data && data.totalPages > 1 && !showSkeleton && (
        <Pagination current={page} total={data.totalPages} onPageChange={setPage} />
      )}
    </PageTransition>
  )
}

export default RecipeListPage
