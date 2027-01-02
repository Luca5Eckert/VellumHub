import type { Meta, StoryObj } from '@storybook/react-vite'
import { useState } from 'react'
import { expect, fn } from 'storybook/test'
import { Onboarding } from './Onboarding'

const meta = {
  component: Onboarding,
  args: {
    genres: ['Science Fiction', 'Fantasy', 'Adventure', 'Romance', 'Horror'],
    selected: [],
    editing: false,
    pending: false,
    error: '',
    onSkip: fn(),
    onSave: fn(),
    onChange: fn(),
  },
  render: function Example(args) {
    const [selected, setSelected] = useState<string[]>(args.selected)
    return (
      <Onboarding
        {...args}
        selected={selected}
        onChange={(value) =>
          setSelected((current) =>
            current.includes(value) ? current.filter((item) => item !== value) : [...current, value],
          )
        }
      />
    )
  },
} satisfies Meta<typeof Onboarding>
export default meta
type Story = StoryObj<typeof meta>
export const ChooseGenres: Story = {
  play: async ({ canvas, userEvent }) => {
    const save = canvas.getByRole('button', { name: 'Continuar' })
    await expect(save).toBeDisabled()
    for (const item of canvas.getAllByRole('checkbox').slice(0, 3)) {
      item.focus()
      await userEvent.keyboard(' ')
    }
    await expect(save).toBeEnabled()
  },
}
