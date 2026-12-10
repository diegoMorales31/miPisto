import type { Plugin } from 'chart.js'
import { Bar } from 'react-chartjs-2'
import { categorySlices, percentages } from '@/lib/chart-data'
import { pastel } from '@/lib/colors'
import { formatMoney } from '@/lib/format'
import type { CategoryTotal } from '@/lib/types'
import { useChartTheme } from './chart-theme'

/** Columns shown at most; the rest is folded into "Other", as in the mockup's five columns. */
const MAX_COLUMNS = 5

/** Writes each category's share above its column (Chart.js has no built-in value labels). */
const percentLabels = (labels: string[], color: string, font: string): Plugin<'bar'> => ({
  id: 'percentLabels',
  afterDatasetsDraw(chart) {
    const track = chart.getDatasetMeta(0)
    const { ctx } = chart
    ctx.save()
    ctx.fillStyle = color
    ctx.font = `500 12px ${font}`
    ctx.textAlign = 'center'
    ctx.textBaseline = 'top'
    track.data.forEach((bar, i) => {
      const { x, y } = bar.getProps(['x', 'y'], true)
      ctx.fillText(labels[i], x, y + 10)
    })
    ctx.restore()
  },
})

/**
 * "Spending report" from the mockups: one tall rounded column per category, a soft track behind it,
 * the column filled to its share of the month's spending, percentage on top, legend below.
 */
export function CategoryColumns({ categories }: { categories: CategoryTotal[] }) {
  const theme = useChartTheme()
  const slices = categorySlices(categories, MAX_COLUMNS)
  const shares = percentages(slices.map((s) => s.amount))
  const colors = slices.map((s) => pastel(s.color))
  // Leave room under the label inside the track: the fill never reaches the very top.
  const fill = shares.map((p) => Math.max(p * 0.8, p > 0 ? 6 : 0))

  return (
    <div className="flex flex-col gap-5">
      <div className="h-52 w-full">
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
              x: { display: false },
              y: { display: false, min: 0, max: 100 },
            },
            plugins: { legend: { display: false }, tooltip: { enabled: false } },
          }}
          plugins={[percentLabels(shares.map((p) => `${p}%`), theme.text, theme.font.family)]}
        />
      </div>
      <ul className="flex flex-col gap-2 text-sm">
        {slices.map((s, i) => (
          <li key={s.categoryId ?? s.name} className="flex min-w-0 items-center gap-2">
            <span aria-hidden className="size-3 shrink-0 rounded-[4px]" style={{ backgroundColor: colors[i] }} />
            <span className="min-w-0 flex-1 truncate">{s.name}</span>
            <span className="text-xs text-muted-foreground tabular">{shares[i]}%</span>
            <span className="w-24 text-right font-medium tabular">{formatMoney(s.amount)}</span>
          </li>
        ))}
      </ul>
    </div>
  )
}
