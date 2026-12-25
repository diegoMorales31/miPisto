import type { ChartType, Plugin } from 'chart.js'

export interface PercentLabelsOptions {
  labels: string[]
  color: string
  font: string
}

declare module 'chart.js' {
  // eslint-disable-next-line @typescript-eslint/no-unused-vars
  interface PluginOptionsByType<TType extends ChartType> {
    percentLabels?: PercentLabelsOptions
  }
}

/**
 * Writes each category's share above its column (Chart.js has no built-in value labels). The texts come from
 * the chart's options, which are updated with the data: plugins themselves are fixed when the chart is
 * created, so texts kept in here would stay as they were first drawn.
 */
export const percentLabels: Plugin<'bar', PercentLabelsOptions> = {
  id: 'percentLabels',
  afterDatasetsDraw(chart, _args, { labels, color, font }) {
    const { ctx } = chart
    ctx.save()
    ctx.fillStyle = color
    ctx.font = `500 12px ${font}`
    ctx.textAlign = 'center'
    ctx.textBaseline = 'top'
    chart.getDatasetMeta(0).data.forEach((bar, i) => {
      const { x, y } = bar.getProps(['x', 'y'], true)
      ctx.fillText(labels[i] ?? '', x, y + 10)
    })
    ctx.restore()
  },
}
