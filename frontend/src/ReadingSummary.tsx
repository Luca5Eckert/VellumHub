import { formatISO, parseISO } from 'date-fns'
import { useState } from 'react'
import { errorMessage, type api, type Stats } from './api'
import { Button } from './Button'
import { genreLabel } from './ui'

type Period = 'month' | 'year'

export function ReadingSummary({ client }: { client: Pick<ReturnType<typeof api>, 'stats'> }) {
  const [result, setResult] = useState<{ period: Period; stats: Stats }>()
  const [pending, setPending] = useState(false)
  const [error, setError] = useState('')
  async function load(period: Period) {
    setPending(true)
    setError('')
    try {
      const date = formatISO(new Date(), { representation: 'date' })
      const { timeZone } = Intl.DateTimeFormat().resolvedOptions()
      const stats = await client.stats(period, date, timeZone)
      setResult({ stats, period })
    } catch (cause) {
      setError(errorMessage(cause))
    } finally {
      setPending(false)
    }
  }
  return (
    <section aria-labelledby="summary-title" className="summary">
      <h2 id="summary-title">Seu ritmo de leitura</h2>
      <div className="actions">
        {(['month', 'year'] as const).map((period) => (
          <Button
            key={period}
            disabled={pending}
            aria-pressed={period === result?.period}
            variant={result?.period === period ? 'primary' : 'secondary'}
            onClick={() => void load(period)}
          >
            {period === 'month' ? 'Este mês' : 'Este ano'}
          </Button>
        ))}
      </div>
      {pending && <p role="status">Calculando seu ritmo…</p>}
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      {result && !pending && !error && <SummaryData {...result} />}
    </section>
  )
}

export function SummaryData({ period, stats }: { period: Period; stats: Stats }) {
  const label = new Intl.DateTimeFormat(
    'pt-BR',
    period === 'month' ? { day: '2-digit', month: 'short' } : { month: 'long' },
  )
  const max = Math.max(1, ...stats.series.map((item) => item.pages))
  return (
    <div aria-live="polite">
      <p className="summary-total">{stats.pages} páginas</p>
      <p className="muted">
        {stats.change > 0 ? '+' : ''}
        {stats.change} em relação ao {period === 'month' ? 'mês' : 'ano'} anterior
      </p>
      <dl className="summary-facts">
        <div>
          <dt>Dias de leitura</dt>
          <dd>{stats.readingDays}</dd>
        </div>
        <div>
          <dt>Sequência atual</dt>
          <dd>{stats.streak} dias</dd>
        </div>
        <div>
          <dt>Leituras concluídas</dt>
          <dd>{stats.completedBooks}</dd>
        </div>
      </dl>
      {stats.readingDays > 0 ? (
        <>
          <details>
            <summary>Páginas por {period === 'month' ? 'dia' : 'mês'}</summary>
            {stats.series.map((item) => (
              <div className="summary-bar" key={item.date}>
                <time dateTime={item.date}>{label.format(parseISO(item.date))}</time>
                <progress max={max} value={Math.max(0, item.pages)} aria-hidden="true" />
                <span>{item.pages}</span>
              </div>
            ))}
          </details>
          <h3>Páginas por gênero</h3>
          <ul>
            {stats.genres.map((item) => (
              <li key={item.name}>
                {genreLabel(item.name)} · {item.pages}
              </li>
            ))}
          </ul>
        </>
      ) : (
        <p>Ainda não há páginas lidas neste período.</p>
      )}
    </div>
  )
}
