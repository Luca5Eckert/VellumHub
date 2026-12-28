import type { Meta, StoryObj } from '@storybook/react-vite'
import { BookLink } from './ui'

const book = { id: 'story-book', title: 'Duna', author: 'Frank Herbert', description: null, genres: ['Science Fiction', 'Adventure'] }

const meta = {
  component: BookLink,
  parameters: { a11y: { test: 'error', config: { rules: [{ id: 'heading-order', enabled: false }] } } },
  args: { book, genres: ['Science Fiction'] },
} satisfies Meta<typeof BookLink>

export default meta
type Story = StoryObj<typeof meta>
export const OneGenre: Story = {}
export const ManyGenres: Story = { args: { genres: ['Science Fiction', 'Adventure', 'Fantasy'] } }
export const LongTitle: Story = { args: { book: { ...book, title: 'O guia definitivo do mochileiro das galáxias e outras histórias extraordinariamente compridas' } } }
