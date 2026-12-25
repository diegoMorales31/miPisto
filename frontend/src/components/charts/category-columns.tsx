import { pastel } from '@/lib/colors'
import { Bar } from 'react-chartjs-2'
import { categoryColumns, percentages } from '@/lib/chart-data'
import { formatMoney } from '@/lib/format'
import type { CategoryTotal } from '@/lib/types'
import { useChartTheme } from './chart-theme'
import { percentLabels } from './percent-labels'

/** How far category colours are mixed towards white: the same softening as the category dots. */
const CATEGORY_SOFTEN = 0.3

/** Columns shown at most, as in the mockup; the smallest categories share the last one, "Rest". */
const MAX_COLUMNS = 5

/**
 * "Spending report": one rounded column per category, a soft track behind it, filled to its share of
 * the month's spending, percentage on top and name below. Each category keeps its own (softened) colour,
 * the same as its dot in the transaction list, so a category looks the same everywhere.
 */
export function CategoryColumns({ categories }: { categories: CategoryTotal[] }) {
  const theme = useChartTheme()
  const slices = categoryColumns(categories, MAX_COLUMNS)
  const shares = percentages(slices.map((s) => s.amount))
  // Each category in its own colour, softened like its dot elsewhere; "Rest" is a mix, so it stays neutral.
  const colors = slices.map((s) => (s.folded ? theme.neutral : pastel(s.color, CATEGORY_SOFTEN)))
  // Below the chart every category has its own line; those inside "Rest" carry the colour of that column.
  const lines = slices.flatMap((s, i) => (s.folded ?? [s]).map((c) => ({ ...c, dot: colors[i], inRest: !!s.folded })))
  // Leave room under the label inside the track: the fill never reaches the very top.
  const fill = shares.map((p) => Math.max(p * 0.8, p > 0 ? 6 : 0))

  return (
    <div className="flex flex-col gap-4">
      <div className="h-40 w-full">
        <Bar
          aria-label="Share of spending per category"
          data={{
            labels: slices.map((s) => s.name),
            datasets: [
              {
                label: 'track',
                data: slices.map(() => 100),
                backgroundColor: theme.track,
                borderRadius: 16,
                borderSkipped: false,
                grouped: false,
                order: 2,
                barPercentage: 0.86,
                categoryPercentage: 1,
              },
              {
                label: 'Share',
                data: fill,
                backgroundColor: colors,
                borderRadius: 14,
                borderSkipped: false,
                grouped: false,
                order: 1,
                barPercentage: 0.86,
                categoryPercentage: 1,
              },
            ],
          }}
          options={{
            maintainAspectRatio: false,
            animation: { duration: 500 },
            events: [],
            scales: {
              x: {
                grid: { display: false },
                border: { display: false },
                ticks: { color: theme.text, font: { ...theme.font, size: 11 }, autoSkip: false, maxRotation: 0,
                  callback: (_, i) => { const n = slices[i]?.name ?? ''; return n.length > 9 ? n.slice(0, 8) + '…' : n } },
              },
              y: { display: false, min: 0, max: 100 },
            },
            plugins: { legend: { display: false }, tooltip: { enabled: false },
              percentLabels: { labels: shares.map((p) => `${p}%`), color: theme.text, font: theme.font.family },
            },
          }}
          plugins={[percentLabels]}
        />
      </div>
      {/* Compact legend: the share is already on each column, so name and amount only, two per row. */}
      <ul className="grid grid-cols-2 gap-x-3 gap-y-1.5 text-xs sm:gap-x-4 sm:text-sm">
        {lines.map((c) => (
          <li key={c.categoryId ?? c.name} className="flex min-w-0 items-center gap-1.5" title={c.inRest ? `${c.name}: part of Rest` : c.name}>
            <span aria-hidden className="size-2.5 shrink-0 rounded-[3px] ring-1 ring-foreground/10" style={{ backgroundColor: c.dot }} />
            <span className="min-w-0 flex-1 truncate">{c.name}</span>
            <span className="shrink-0 font-medium tabular">{formatMoney(c.amount)}</span>
          </li>
        ))}
      </ul>
    </div>
  )
}
