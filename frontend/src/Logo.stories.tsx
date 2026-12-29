import type { Meta, StoryObj } from '@storybook/react-vite'
import { Logo } from './ui'

const meta = {
  component: Logo,
  parameters: { a11y: { test: 'error' } },
} satisfies Meta<typeof Logo>

export default meta
type Story = StoryObj<typeof meta>
export const Default: Story = {}
export const OnBrand: Story = {
  args: { onBrand: true },
  decorators: [Story => <div style={{ padding: 24, background: 'var(--brand)' }}><Story /></div>],
}
