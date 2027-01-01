import { expect, fn } from 'storybook/test'
import type { Meta, StoryObj } from '@storybook/react-vite'
import { Button } from './Button'

const meta = {
  component: Button,
  parameters: { a11y: { test: 'error' } },
} satisfies Meta<typeof Button>

export default meta
type Story = StoryObj<typeof meta>
export const Primary: Story = {
  args: { children: 'Salvar preferências', onClick: fn() },
  play: async ({ canvas, userEvent, args }) => {
    const button = canvas.getByRole('button')
    button.focus()
    await userEvent.keyboard('{Enter}')
    await expect(args.onClick).toHaveBeenCalledTimes(1)
  },
}
export const Secondary: Story = { args: { children: 'Voltar', variant: 'secondary' } }
export const Disabled: Story = { args: { children: 'Salvando…', disabled: true } }
export const Danger: Story = { args: { children: 'Excluir leitura', variant: 'danger' } }
