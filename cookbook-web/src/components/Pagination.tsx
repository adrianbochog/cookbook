interface Props {
  current: number
  total: number
  onPageChange: (page: number) => void
}

const btnBase = 'inline-flex items-center px-3 py-1.5 rounded-lg border border-stone-200 bg-white text-sm font-medium transition-colors hover:bg-stone-50 disabled:opacity-40 disabled:cursor-not-allowed'

const Pagination = ({ current, total, onPageChange }: Props) => (
  <div className="flex items-center justify-center gap-4 mt-8">
    <button className={btnBase} disabled={current === 0} onClick={() => onPageChange(current - 1)}>
      ← Prev
    </button>
    <span className="text-sm text-stone-500">Page {current + 1} of {total}</span>
    <button className={btnBase} disabled={current === total - 1} onClick={() => onPageChange(current + 1)}>
      Next →
    </button>
  </div>
)

export default Pagination
