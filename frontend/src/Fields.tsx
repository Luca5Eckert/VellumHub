import { useId } from 'react'

interface InputProps {
  value: string
  onChange: (value: string) => void
}

export function ReviewField({ value, onChange }: InputProps) {
  const id = useId()
  return (
    <div className="field">
      <label htmlFor={id}>Resenha (opcional)</label>
      <textarea
        id={id}
        aria-describedby={id + '-count'}
        maxLength={1000}
        placeholder="O que você achou do livro?"
        value={value}
        onChange={(event) => onChange(event.target.value)}
      />
      <span id={id + '-count'} className="field-note">
        {value.length}/1000
      </span>
    </div>
  )
}

export function SearchField({ value, onChange }: InputProps) {
  const id = useId()
  return (
    <>
      <label className="sr-only" htmlFor={id}>
        Buscar no catálogo
      </label>
      <input
        id={id}
        type="search"
        value={value}
        onChange={(event) => onChange(event.target.value)}
        placeholder="Buscar livros, autores, ISBN…"
        required
      />
    </>
  )
}
