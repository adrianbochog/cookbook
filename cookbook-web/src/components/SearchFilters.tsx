import { useState, useEffect } from 'react'
import useDebounce from '../hooks/useDebounce'
import type { DietaryTag, FilterField, FilterLogic, FilterRow } from '../types'

// ── Field / operator metadata ──────────────────────────────────────────────

interface OperatorDef {
  label: string
  toRSQL: (value: string) => string
}

interface FieldDef {
  label: string
  inputType: 'text' | 'number' | 'tags'
  operators: OperatorDef[]
  placeholder?: string
}

const DIETARY_TAGS: DietaryTag[] = [
  'VEGETARIAN', 'VEGAN', 'PESCATARIAN',
  'GLUTEN_FREE', 'DAIRY_FREE', 'NUT_FREE', 'HALAL', 'KOSHER',
]

const tagLabel = (t: string) => t.replace(/_/g, ' ').toLowerCase()

const FIELDS: Record<FilterField, FieldDef> = {
  title: {
    label: 'Title',
    inputType: 'text',
    placeholder: 'e.g. pasta',
    operators: [
      { label: 'contains',    toRSQL: v => `title==*${v}*` },
      { label: 'starts with', toRSQL: v => `title==${v}*` },
      { label: 'is',          toRSQL: v => `title=="${v}"` },
      { label: 'is not',      toRSQL: v => `title!="${v}"` },
    ],
  },
  description: {
    label: 'Description',
    inputType: 'text',
    placeholder: 'e.g. classic Italian',
    operators: [
      { label: 'contains', toRSQL: v => `description==*${v}*` },
      { label: 'is',       toRSQL: v => `description=="${v}"` },
    ],
  },
  instructions: {
    label: 'Instructions',
    inputType: 'text',
    placeholder: 'e.g. simmer',
    operators: [
      { label: 'contains', toRSQL: v => `instructions==*${v}*` },
      { label: 'is',       toRSQL: v => `instructions=="${v}"` },
    ],
  },
  servings: {
    label: 'Servings',
    inputType: 'number',
    placeholder: '4',
    operators: [
      { label: '=',  toRSQL: v => `servings==${v}` },
      { label: '≥',  toRSQL: v => `servings=ge=${v}` },
      { label: '>',  toRSQL: v => `servings=gt=${v}` },
      { label: '≤',  toRSQL: v => `servings=le=${v}` },
      { label: '<',  toRSQL: v => `servings=lt=${v}` },
    ],
  },
  dietaryTags: {
    label: 'Dietary tags',
    inputType: 'tags',
    operators: [
      { label: 'include any', toRSQL: v => `dietaryTags=in=(${v})` },
      { label: 'exclude all', toRSQL: v => `dietaryTags=out=(${v})` },
    ],
  },
  ingredient: {
    label: 'Ingredient',
    inputType: 'text',
    placeholder: 'e.g. garlic',
    operators: [
      { label: 'contains',     toRSQL: v => `ingredients.ingredient.name==*${v}*` },
      { label: 'is exactly',   toRSQL: v => `ingredients.ingredient.name=="${v}"` },
      { label: 'not contains', toRSQL: v => `ingredients.ingredient.name!=*${v}*` },
    ],
  },
}

const DEFAULT_OPERATOR: Record<FilterField, string> = {
  title:        'contains',
  description:  'contains',
  instructions: 'contains',
  servings:     '=',
  dietaryTags:  'include any',
  ingredient:   'contains',
}

// ── RSQL builder ───────────────────────────────────────────────────────────

function buildRSQL(rows: FilterRow[], logic: FilterLogic): string {
  const sep = logic === 'AND' ? ';' : ','
  const parts = rows
    .filter(r => r.value.trim() !== '')
    .map(r => {
      const op = FIELDS[r.field].operators.find(o => o.label === r.operator)
      return op ? op.toRSQL(r.value.trim()) : null
    })
    .filter((p): p is string => p !== null)
  return parts.join(sep)
}

// ── Row factory ────────────────────────────────────────────────────────────

function makeRow(field: FilterField = 'title'): FilterRow {
  return {
    id: Math.random().toString(36).slice(2),
    field,
    operator: DEFAULT_OPERATOR[field],
    value: '',
  }
}

// ── Component ──────────────────────────────────────────────────────────────

interface Props {
  onSearch: (filter: string) => void
}

const selectCls =
  'px-2 py-1.5 border border-stone-200 rounded-lg text-sm bg-white ' +
  'focus:outline-none focus:border-orange-400 transition-colors'

const SearchFilters = ({ onSearch }: Props) => {
  const [rows, setRows] = useState<FilterRow[]>([makeRow('title')])
  const [logic, setLogic] = useState<FilterLogic>('AND')

  const rsql = buildRSQL(rows, logic)
  const debouncedRSQL = useDebounce(rsql)

  useEffect(() => {
    onSearch(debouncedRSQL)
  }, [debouncedRSQL])

  const addRow = () => setRows(r => [...r, makeRow()])

  const removeRow = (id: string) =>
    setRows(r => r.length === 1 ? r : r.filter(row => row.id !== id))

  const updateRow = (id: string, patch: Partial<FilterRow>) =>
    setRows(r =>
      r.map(row => {
        if (row.id !== id) return row
        const next = { ...row, ...patch }
        if (patch.field && patch.field !== row.field) {
          next.operator = DEFAULT_OPERATOR[patch.field]
          next.value = ''
        }
        return next
      }),
    )

  const clearAll = () => { setRows([makeRow('title')]); setLogic('AND') }

  const hasActive = rows.some(r => r.value.trim() !== '')

  return (
    <div className="bg-white border border-stone-200 rounded-xl p-4 mb-6 flex flex-col gap-3 shadow-sm">

      {/* Header */}
      <div className="flex items-center justify-between">
        <div className="flex items-center gap-3">
          <span className="text-xs font-semibold text-stone-400 uppercase tracking-wide">
            Filter recipes
          </span>
          {rows.length > 1 && (
            <div className="flex rounded-lg border border-stone-200 overflow-hidden text-xs font-semibold">
              {(['AND', 'OR'] as FilterLogic[]).map(l => (
                <button
                  key={l}
                  type="button"
                  onClick={() => setLogic(l)}
                  className={`px-2.5 py-1 transition-colors ${
                    logic === l
                      ? 'bg-orange-600 text-white'
                      : 'bg-white text-stone-500 hover:bg-stone-50'
                  }`}
                >
                  {l}
                </button>
              ))}
            </div>
          )}
        </div>
        <div className="flex items-center gap-2">
          {hasActive && (
            <button
              type="button"
              onClick={clearAll}
              className="text-xs text-stone-400 hover:text-red-500 transition-colors underline"
            >
              Clear all
            </button>
          )}
          <button
            type="button"
            onClick={addRow}
            className="flex items-center gap-1 px-2.5 py-1.5 rounded-lg border border-stone-200 bg-stone-50 text-xs font-medium text-stone-600 hover:bg-stone-100 transition-colors"
          >
            + Add filter
          </button>
        </div>
      </div>

      {/* Filter rows */}
      <div className="flex flex-col gap-2">
        {rows.map((row, idx) => (
          <FilterRowUI
            key={row.id}
            row={row}
            isFirst={idx === 0}
            logic={logic}
            onChange={patch => updateRow(row.id, patch)}
            onRemove={() => removeRow(row.id)}
            canRemove={rows.length > 1}
            selectCls={selectCls}
          />
        ))}
      </div>

      {/* Live RSQL preview */}
      {rsql && (
        <div className="flex items-baseline gap-2 pt-2 border-t border-stone-100">
          <span className="text-[10px] font-semibold text-stone-400 uppercase tracking-wide shrink-0">
            Query
          </span>
          <code className="text-[11px] text-stone-500 font-mono break-all leading-relaxed">
            {rsql}
          </code>
        </div>
      )}
    </div>
  )
}

// ── Filter row ─────────────────────────────────────────────────────────────

interface RowProps {
  row: FilterRow
  isFirst: boolean
  logic: FilterLogic
  onChange: (patch: Partial<FilterRow>) => void
  onRemove: () => void
  canRemove: boolean
  selectCls: string
}

const FilterRowUI = ({ row, isFirst, logic, onChange, onRemove, canRemove, selectCls }: RowProps) => {
  const def = FIELDS[row.field]

  return (
    <div className="flex items-start gap-2">
      {/* Logic connector label */}
      <div className="w-8 shrink-0 flex items-center justify-center pt-2">
        <span className={`text-xs font-semibold ${isFirst ? 'text-stone-400' : 'text-orange-600'}`}>
          {isFirst ? 'IF' : logic}
        </span>
      </div>

      {/* Field */}
      <select
        value={row.field}
        onChange={e => onChange({ field: e.target.value as FilterField })}
        className={`${selectCls} w-36 shrink-0`}
      >
        {(Object.keys(FIELDS) as FilterField[]).map(k => (
          <option key={k} value={k}>{FIELDS[k].label}</option>
        ))}
      </select>

      {/* Operator */}
      <select
        value={row.operator}
        onChange={e => onChange({ operator: e.target.value })}
        className={`${selectCls} w-28 shrink-0`}
      >
        {def.operators.map(op => (
          <option key={op.label} value={op.label}>{op.label}</option>
        ))}
      </select>

      {/* Value */}
      <div className="flex-1 min-w-0">
        {def.inputType === 'tags' ? (
          <TagPicker value={row.value} onChange={v => onChange({ value: v })} />
        ) : (
          <input
            type={def.inputType === 'number' ? 'number' : 'text'}
            min={def.inputType === 'number' ? 1 : undefined}
            value={row.value}
            onChange={e => onChange({ value: e.target.value })}
            placeholder={def.placeholder ?? `Enter ${def.label.toLowerCase()}…`}
            className="w-full px-3 py-1.5 border border-stone-200 rounded-lg text-sm bg-white focus:outline-none focus:border-orange-400 transition-colors"
          />
        )}
      </div>

      {/* Remove */}
      <button
        type="button"
        onClick={onRemove}
        disabled={!canRemove}
        className="shrink-0 w-7 h-7 mt-0.5 flex items-center justify-center rounded-lg text-stone-400 hover:text-red-500 hover:bg-red-50 transition-colors disabled:opacity-20 disabled:cursor-not-allowed"
        aria-label="Remove filter"
      >
        ✕
      </button>
    </div>
  )
}

// ── Tag multi-select ───────────────────────────────────────────────────────

const TagPicker = ({ value, onChange }: { value: string; onChange: (v: string) => void }) => {
  const selected = value ? (value.split(',') as DietaryTag[]) : []

  const toggle = (tag: DietaryTag) => {
    const next = selected.includes(tag)
      ? selected.filter(t => t !== tag)
      : [...selected, tag]
    onChange(next.join(','))
  }

  return (
    <div className="flex flex-wrap gap-1.5 px-2 py-1.5 border border-stone-200 rounded-lg bg-white min-h-[34px]">
      {DIETARY_TAGS.map(tag => (
        <button
          key={tag}
          type="button"
          onClick={() => toggle(tag)}
          className={`px-2 py-0.5 rounded-full border text-xs font-medium capitalize transition-all ${
            selected.includes(tag)
              ? 'bg-orange-600 border-orange-600 text-white'
              : 'bg-white border-stone-200 text-stone-500 hover:border-orange-400 hover:text-orange-600'
          }`}
        >
          {tagLabel(tag)}
        </button>
      ))}
    </div>
  )
}

export default SearchFilters
