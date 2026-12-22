import { BarController, BarElement, CategoryScale, Chart, LinearScale } from 'chart.js'
import { expect, it } from 'vitest'
import { percentLabels } from './percent-labels'

Chart.register(BarController, BarElement, CategoryScale, LinearScale)

/** A canvas that only remembers the texts written on it. */
function fakeCanvas() {
  const texts: string[] = []
  const canvas = { width: 300, height: 150, style: {}, getAttribute: () => null, setAttribute: () => {}, addEventListener: () => {}, removeEventListener: () => {} }
  const context = new Proxy({} as Record<string, unknown>, {
    get: (target, key: string) => {
      if (key === 'canvas') return canvas
      if (key === 'fillText') return (text: string) => texts.push(text)
      if (key === 'measureText') return () => ({ width: 10 })
      return target[key] ?? (() => {})
    },
  })
  return { context: Object.assign(canvas, { getContext: () => context }), texts }
}

it('writes the new percentages when the data of the same chart changes', () => {
  const { context, texts } = fakeCanvas()
  const options = (labels: string[]) => ({
    responsive: false, animation: false as const, events: [],
    scales: { x: { display: false }, y: { display: false } },
    plugins: { percentLabels: { labels, color: '#000', font: 'sans-serif' } },
  })
  const chart = new Chart(context as unknown as HTMLCanvasElement, {
    type: 'bar',
    data: { labels: ['Food', 'Transport'], datasets: [{ data: [100, 100] }] },
    options: options(['75%', '25%']),
    plugins: [percentLabels],
  })
  expect(texts.slice(-2)).toEqual(['75%', '25%'])

  chart.options = options(['60%', '40%'])
  chart.update()

  expect(texts.slice(-2)).toEqual(['60%', '40%'])
})
