const RecipeCardSkeleton = () => (
  <div className="bg-white border border-stone-200 rounded-xl p-5 flex flex-col gap-3" aria-hidden="true">
    <div className="animate-shimmer h-5 w-2/3 rounded-md" />
    <div className="animate-shimmer h-3.5 w-full rounded-md" />
    <div className="animate-shimmer h-3.5 w-1/2 rounded-md" />
    <div className="flex gap-2">
      <div className="animate-shimmer h-5 w-16 rounded-full" />
      <div className="animate-shimmer h-5 w-16 rounded-full" />
    </div>
  </div>
)

export default RecipeCardSkeleton
