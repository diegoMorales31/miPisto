import { Bar } from 'react-chartjs-2'
import { trendSeries } from '@/lib/chart-data'
import { formatMoney } from '@/lib/format'
import type { MonthTotals } from '@/lib/types'
import { useChartTheme } from './chart-theme'

export function TrendBar({ trend }: { trend: MonthTotals[] }) {
  const theme = useChartTheme()
  const series = trendSeries(trend)
  // Axis labels: "1,5k €" (Spanish "mil" would read oddly next to English labels).
  const axis = (v: number) =>
    v >= 1000 ? `${(v / 1000).toLocaleString('es-ES', { maximumFractionDigits: 1 })}k €` : `${v} €`
  return (
    <div className="h-64 w-full">
      <Bar
        aria-label="Spent and income per month"
        data={{
          labels: series.labels,
          datasets: [
            { label: 'Income', data: series.income, backgroundColor: theme.income, borderRadius: 10, borderSkipped: false, maxBarThickness: 18 },
            { label: 'Spent', data: series.spent, backgroundColor: theme.spent, borderRadius: 10, borderSkipped: false, maxBarThickness: 18 },
          ],
        }}
        options={{
          maintainAspectRatio: false,
          interaction: { mode: 'index', intersect: false },
          scales: {
            x: { grid: { display: false }, border: { display: false }, ticks: { color: theme.text, font: theme.font } },
            y: {
              beginAtZero: true,
              grid: { color: theme.grid, drawTicks: false },
              border: { display: false },
              ticks: { color: theme.text, font: theme.font, maxTicksLimit: 5, callback: (v) => axis(Number(v)) },
            },
          },
          plugins: {
            legend: {
              position: 'bottom',
              align: 'start',
              labels: { color: theme.text, font: theme.font, usePointStyle: true, pointStyle: 'rectRounded', boxWidth: 10, padding: 16 },
            },
            tooltip: {
              bodyFont: theme.font,
              callbacks: { label: (ctx) => ` ${ctx.dataset.label}: ${formatMoney(Number(ctx.raw))}` },
            },
          },
        }}
      />
    </div>
  )
}
