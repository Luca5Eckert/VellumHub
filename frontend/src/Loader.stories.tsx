import type { Meta, StoryObj } from '@storybook/react-vite'
import { Loader } from './ui'

const meta = {
  component: Loader,
  parameters: { a11y: { test: 'error' } },
} satisfies Meta<typeof Loader>

export default meta
type Story = StoryObj<typeof meta>
export const Default: Story = { args: { children: 'Carregando sua biblioteca…' } }
