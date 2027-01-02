import type { Meta, StoryObj } from '@storybook/react-vite'
import { SummaryData } from './ReadingSummary'

const empty = { pages: 0, change: 0, readingDays: 0, completedBooks: 0, streak: 0, genres: [], series: [] }
export default { component: SummaryData } satisfies Meta<typeof SummaryData>
type Story = StoryObj<typeof SummaryData>
export const Empty: Story = { args: { period: 'month', stats: empty } }
export const Active: Story = {
  args: {
    period: 'year',
    stats: {
      ...empty,
      pages: 30,
      change: 12,
      readingDays: 1,
      streak: 1,
      genres: [{ name: 'Fantasy', pages: 30 }],
      series: [{ date: '2026-05-01', pages: 30 }],
    },
  },
}
