import { Doughnut } from 'react-chartjs-2'
import { categorySlices } from '@/lib/chart-data'
import { formatMoney } from '@/lib/format'
import type { CategoryTotal } from '@/lib/types'
import { useChartTheme } from './chart-theme'

export function CategoryDoughnut({ categories, total }: { categories: CategoryTotal[]; total: number }) {
  const theme = useChartTheme()
  const slices = categorySlices(categories)
  return (
    <div className="relative mx-auto aspect-square w-full max-w-60">
      <Doughnut
        aria-label="Spending by category"
        data={{
          labels: slices.map((s) => s.name),
          datasets: [
            {
              data: slices.map((s) => s.amount),
              backgroundColor: slices.map((s) => s.color),
              borderColor: theme.card,
              borderWidth: 3,
              hoverOffset: 6,
            },
          ],
        }}
        options={{
          cutout: '72%',
          maintainAspectRatio: true,
          plugins: {
            legend: { display: false },
            tooltip: {
              bodyFont: theme.font,
              callbacks: { label: (ctx) => ` ${ctx.label}: ${formatMoney(Number(ctx.raw))}` },
            },
          },
        }}
      />
      <div className="pointer-events-none absolute inset-0 flex flex-col items-center justify-center">
        <span className="text-xs text-muted-foreground">Spent</span>
        <span className="tabular text-lg font-semibold">{formatMoney(total)}</span>
      </div>
    </div>
  )
}
