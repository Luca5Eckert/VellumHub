import type { Meta, StoryObj } from '@storybook/react-vite'
import { useState } from 'react'
import { expect } from 'storybook/test'
import { ReviewField, SearchField } from './Fields'

const meta = { title: 'Forms/Reading' } satisfies Meta
export default meta
type Story = StoryObj<typeof meta>

function FieldExample({ search = false }: { search?: boolean }) {
  const [value, setValue] = useState('')
  const Field = search ? SearchField : ReviewField
  return <Field value={value} onChange={setValue} />
}

export const Search: Story = { render: () => <FieldExample search /> }
export const Review: Story = {
  render: () => <FieldExample />,
  play: async ({ canvas, userEvent }) => {
    const field = canvas.getByRole('textbox', { name: 'Resenha (opcional)' })
    await userEvent.type(field, 'Releitura')
    await expect(canvas.getByText('9/1000')).toBeVisible()
    await expect(field).toHaveAttribute('maxlength', '1000')
  },
}
