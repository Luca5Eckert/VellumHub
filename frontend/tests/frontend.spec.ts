import AxeBuilder from '@axe-core/playwright'
import { expect, test, type Page } from '@playwright/test'

async function openLibrary(page: Page, { saved = [] as string[], recommended = ['Science Fiction'], title = 'Duna' } = {}) {
  await page.addInitScript(() => {
    sessionStorage.setItem('oidc.user:http://127.0.0.1:9000:vellumhub-web', JSON.stringify({
      access_token: 'fixture-token', token_type: 'Bearer',
      profile: { sub: 'fixture-user' }, expires_at: Math.floor(Date.now() / 1000) + 300,
    }))
  })
  const book = { id: 'fixture-book', title, author: 'Frank Herbert', description: 'Uma viagem a Arrakis.', pageCount: 400, genres: recommended }
  await page.route('http://127.0.0.1:8080/api/v1/**', async route => {
    const path = new URL(route.request().url()).pathname
    await route.fulfill({ json: path.endsWith('/genres') ? { genres: ['Science Fiction', 'Fantasy', 'Adventure', 'Horror'] }
      : path.endsWith('/preferences') ? { genres: saved }
        : path.endsWith('/reading-list') ? []
          : path.endsWith('/recommendations') || path.endsWith('/books') ? [book] : book })
  })
  await page.goto('/')
}

// The accessibility addon also runs axe on load, and two runs cannot overlap. The manual mode leaves the audit to the test.
async function openStory(page: Page, id: string) {
  await page.goto(`http://127.0.0.1:6006/iframe.html?id=${id}&viewMode=story&globals=a11y.manual:!true`)
  // The first story waits for Storybook to compile its dependencies.
  await expect(page.locator('#storybook-root > *').first()).toBeAttached({ timeout: 20_000 })
}

test('signed-out view is usable by keyboard on mobile and supports dark theme', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto('/')
  await expect(page.getByRole('heading', { name: 'Entrar' })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Entrar' })).toBeVisible()
  await page.keyboard.press('Tab')
  await expect(page.getByRole('button', { name: 'Tema escuro' })).toBeFocused()
  await page.keyboard.press('Space')
  await expect(page.locator('html')).toHaveAttribute('data-theme', 'dark')
  await page.keyboard.press('Tab')
  await expect(page.getByRole('button', { name: 'Entrar' })).toBeFocused()
  expect((await new AxeBuilder({ page }).analyze()).violations).toEqual([])
})

test('Storybook Button supports keyboard activation and passes accessibility audit', async ({ page }) => {
  await openStory(page, 'button--primary')
  const button = page.getByRole('button', { name: 'Salvar preferências' })
  await expect(button).toBeVisible()
  await button.evaluate(element => element.onclick = () => element.setAttribute('data-activated', 'true'))
  await button.focus()
  await page.keyboard.press('Enter')
  await expect(button).toHaveAttribute('data-activated', 'true')
  expect((await new AxeBuilder({ page }).include('#storybook-root').analyze()).violations).toEqual([])
})

for (const { viewport, colorScheme } of [
  { viewport: { width: 390, height: 844 }, colorScheme: 'light' },
  { viewport: { width: 1440, height: 900 }, colorScheme: 'dark' },
  { viewport: { width: 390, height: 844 }, colorScheme: 'dark' },
  { viewport: { width: 1440, height: 900 }, colorScheme: 'light' },
] as const) {
  test(`saves onboarding, rates a book and updates an active reading at ${viewport.width}px in ${colorScheme} mode`, async ({ page }) => {
    const capture = async (name: string) => {
      await page.evaluate(() => document.fonts.ready.then(() => undefined))
      expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
      await page.screenshot({ path: `visual-evidence/${viewport.width}-${colorScheme}-${name}.png`, animations: 'disabled' })
    }
    await page.setViewportSize(viewport)
    await page.emulateMedia({ colorScheme })
    await page.goto('/')
    await expect(page.getByRole('heading', { name: 'Entrar' })).toBeVisible()
    await capture('login')
    await page.addInitScript(() => {
      sessionStorage.setItem('oidc.user:http://127.0.0.1:9000:vellumhub-web', JSON.stringify({
        access_token: 'fixture-token', token_type: 'Bearer',
        profile: { sub: 'fixture-user' }, expires_at: Math.floor(Date.now() / 1000) + 300,
      }))
    })
    const book = { id: 'fixture-book', title: 'Duna', author: 'Frank Herbert',
      description: 'Uma viagem a Arrakis.', pageCount: 400, genres: ['Science Fiction'] }
    let recommendationAttempts = 0
    const readings: Array<{ id: string, readingNumber: number, status: string, currentPage: number,
      pageCount: number, targetEndDate: string | null }> = []
    const writes: Array<{ path: string, body: unknown }> = []
    await page.route('http://127.0.0.1:8080/api/v1/**', async route => {
      const request = route.request()
      const path = new URL(request.url()).pathname
      if (request.method() !== 'GET') {
        const body = request.postDataJSON()
        writes.push({ path, body })
        if (path.endsWith('/readings')) {
          const number = readings.length + 1
          readings.unshift({ id: `reading-${number}`, readingNumber: number,
            status: 'READING', currentPage: 0, pageCount: book.pageCount, targetEndDate: null })
          await route.fulfill({ status: 201, json: readings[0] })
          return
        }
        if (request.method() === 'DELETE' && path.includes('/readings/')) {
          const index = readings.findIndex(item => path.endsWith('/' + item.id))
          readings.splice(index, 1)
          await route.fulfill({ status: 204 })
          return
        }
        if (path.includes('/readings/')) {
          const current = readings[0]
          if (path.endsWith('/progress')) current.currentPage = body.page ?? body.percentage * book.pageCount / 100
          if (path.endsWith('/status')) {
            current.status = body.status
            if (body.status === 'COMPLETED') current.currentPage = book.pageCount
          }
          if (path.endsWith('/target')) current.targetEndDate = body.targetEndDate
          await route.fulfill({ json: current })
          return
        }
        await route.fulfill({ json: path.endsWith('/preferences') ? body : {} })
        return
      }
      if (path.endsWith('/recommendations') && ++recommendationAttempts === 1) {
        await route.fulfill({ status: 503, json: {} })
        return
      }
      const data = path.endsWith('/genres') ? { genres: ['Science Fiction', 'Fantasy', 'Adventure'] }
        : path.endsWith('/preferences') ? { genres: [] }
        : path.endsWith('/recommendations') ? [book]
          : path.endsWith('/readings') ? readings
          : path.endsWith('/reading-list') ? []
            : path.endsWith('/books') ? [book] : book
      await route.fulfill({ json: data })
    })
    await page.goto('/')
    const save = page.getByRole('button', { name: 'Continuar' })
    await expect(save).toBeDisabled()
    await capture('genres')
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
    for (const name of ['Ficção científica', 'Fantasia', 'Aventura']) {
      await page.getByRole('checkbox', { name }).press('Space')
    }
    await save.press('Enter')
    await expect(page.getByRole('heading', { name: 'Quais você já leu?' })).toBeFocused()
    await capture('onboarding')
    await page.getByRole('checkbox', { name: 'Duna' }).press('Space')
    await page.getByRole('button', { name: 'Ver minhas recomendações' }).press('Enter')
    await expect(page.getByText('Preferências salvas.')).toBeVisible()
    await expect(page.getByRole('alert')).toHaveText('As recomendações estão indisponíveis no momento.')
    await page.getByRole('button', { name: 'Tentar carregar novamente' }).press('Enter')
    const why = page.getByRole('button', { name: 'Por que este livro?' })
    await expect(why).toBeVisible()
    await capture('recommendations')
    await why.press('Enter')
    await expect(page.getByRole('dialog')).toBeVisible()
    expect((await new AxeBuilder({ page }).include('dialog').analyze()).violations).toEqual([])
    await expect(page.getByText('Gêneros em comum')).toBeVisible()
    await capture('why')
    await page.keyboard.press('Escape')
    await expect(page.getByRole('dialog')).toHaveCount(0)
    await page.getByRole('button', { name: 'Ver livro' }).press('Enter')
    await expect(page.getByRole('heading', { name: 'Duna' })).toBeVisible()
    await expect(page.getByRole('button', { name: 'Avaliar livro' })).toBeEnabled()
    await capture('book')
    await page.getByRole('button', { name: 'Avaliar livro' }).press('Enter')
    await page.getByRole('radio', { name: '5 de 5 · Adorei' }).press('ArrowLeft')
    await page.getByLabel('Resenha (opcional)').fill('Boa leitura.')
    await capture('rating')
    await page.getByRole('button', { name: 'Salvar avaliação' }).press('Enter')
    await expect(page.getByRole('status')).toHaveText('Avaliação enviada.')
    await expect(page.getByRole('button', { name: 'Atualizar progresso' })).toHaveCount(0)
    await page.getByRole('button', { name: 'Iniciar leitura' }).press('Enter')
    await page.getByRole('dialog').getByRole('button', { name: 'Iniciar leitura' }).press('Enter')
    await expect(page.getByRole('status')).toHaveText('Leitura iniciada.')
    await page.getByRole('button', { name: 'Atualizar progresso' }).press('Enter')
    await page.getByLabel('Página atual').fill('42')
    await capture('progress')
    await page.getByRole('button', { name: 'Salvar progresso' }).press('Enter')
    await expect(page.getByRole('status')).toHaveText('Progresso atualizado.')
    await page.getByRole('button', { name: 'Pausar' }).press('Enter')
    await expect(page.getByRole('button', { name: 'Retomar' })).toBeVisible()
    await page.getByRole('button', { name: 'Retomar' }).press('Enter')
    await expect(page.getByRole('button', { name: 'Meta de término' })).toBeEnabled()
    await page.getByRole('button', { name: 'Meta de término' }).press('Enter')
    await page.getByLabel('Data de término').fill('2099-12-31')
    await page.getByRole('button', { name: 'Salvar meta' }).press('Enter')
    await expect(page.getByRole('status')).toHaveText('Meta salva.')
    await page.getByRole('button', { name: 'Concluir' }).press('Enter')
    await page.getByRole('button', { name: 'Iniciar releitura' }).press('Enter')
    await page.getByRole('dialog').getByRole('button', { name: 'Iniciar releitura' }).press('Enter')
    await expect(page.getByRole('list', { name: 'Histórico de leituras' }).getByRole('listitem')).toHaveCount(2)
    await page.getByRole('button', { name: 'Abandonar' }).press('Enter')
    await expect(page.getByRole('status')).toHaveText('Abandonada.')
    await page.getByRole('button', { name: 'Excluir 2ª leitura' }).press('Enter')
    await expect(page.getByRole('dialog')).toContainText('O progresso, as notas e as citações desta leitura serão apagados.')
    await page.getByRole('dialog').getByRole('button', { name: 'Cancelar' }).press('Enter')
    await expect(page.getByRole('list', { name: 'Histórico de leituras' }).getByRole('listitem')).toHaveCount(2)
    await page.getByRole('button', { name: 'Excluir 2ª leitura' }).press('Enter')
    await page.getByRole('dialog').getByRole('button', { name: 'Excluir leitura' }).press('Enter')
    await expect(page.getByRole('status')).toHaveText('Leitura excluída.')
    await expect(page.getByRole('list', { name: 'Histórico de leituras' }).getByRole('listitem')).toHaveCount(1)
    expect(writes).toEqual([
      { path: '/api/v1/users/me/preferences', body: { genres: ['Science Fiction', 'Fantasy', 'Adventure'] } },
      { path: '/api/v1/engagement/reactions', body: { bookId: book.id, typeReaction: 'POSITIVE' } },
      { path: '/api/v1/engagement/rating', body: { bookId: book.id, stars: 4, review: 'Boa leitura.' } },
      { path: '/api/v1/catalog/book-progress/fixture-book/readings', body: {} },
      { path: '/api/v1/catalog/book-progress/fixture-book/readings/reading-1/progress', body: { page: 42 } },
      { path: '/api/v1/catalog/book-progress/fixture-book/readings/reading-1/status', body: { status: 'PAUSED' } },
      { path: '/api/v1/catalog/book-progress/fixture-book/readings/reading-1/status', body: { status: 'READING' } },
      { path: '/api/v1/catalog/book-progress/fixture-book/readings/reading-1/target', body: { targetEndDate: '2099-12-31' } },
      { path: '/api/v1/catalog/book-progress/fixture-book/readings/reading-1/status', body: { status: 'COMPLETED' } },
      { path: '/api/v1/catalog/book-progress/fixture-book/readings', body: {} },
      { path: '/api/v1/catalog/book-progress/fixture-book/readings/reading-2/status', body: { status: 'ABANDONED' } },
      { path: '/api/v1/catalog/book-progress/fixture-book/readings/reading-2', body: null },
    ])
  })
}

test('reason dialog links the book to the shared genres', async ({ page }) => {
  await page.setViewportSize({ width: 320, height: 700 })
  await openLibrary(page, { saved: ['Horror', 'Science Fiction', 'Fantasy'], recommended: ['Science Fiction', 'Fantasy', 'Adventure'],
    title: 'Um título extraordinariamente comprido para caber em uma coluna estreita' })
  await page.getByRole('button', { name: 'Por que este livro?' }).click()
  const dialog = page.getByRole('dialog')
  await expect(dialog.getByRole('heading', { name: 'Gêneros em comum' })).toBeVisible()
  await expect(dialog.getByText('Ficção científica', { exact: true })).toBeVisible()
  await expect(dialog.getByText('Ficção científica, Fantasia', { exact: true })).toBeVisible()
  const mark = (await dialog.locator('.book-link-mark').boundingBox())!
  const genre = (await dialog.locator('.book-link-genre').boundingBox())!
  const cover = (await dialog.locator('.cover').boundingBox())!
  expect(genre.x + genre.width).toBeLessThan(mark.x)
  expect(mark.x + mark.width).toBeLessThan(cover.x)
  expect(await dialog.evaluate(element => element.scrollWidth <= element.clientWidth)).toBe(true)
})

test('reason dialog keeps the plain book summary without shared genres', async ({ page }) => {
  await openLibrary(page, { saved: ['Horror', 'Fantasy', 'Adventure'] })
  await page.getByRole('button', { name: 'Por que este livro?' }).click()
  const dialog = page.getByRole('dialog')
  await expect(dialog.getByText('Frank Herbert')).toBeVisible()
  await expect(dialog.getByText('Gêneros em comum')).toHaveCount(0)
  await expect(dialog.locator('.book-link-mark')).toHaveCount(0)
})

test('loader cycles its frames and stays on the second one with reduced motion', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' })
  let release = () => {}
  const held = new Promise<void>(resolve => { release = resolve })
  await openLibrary(page, { saved: ['Science Fiction', 'Fantasy', 'Horror'] })
  await page.route('**/reading-list', async route => { await held; await route.fulfill({ json: [] }) })
  await page.reload()
  await expect(page.getByRole('status')).toHaveText('Carregando sua biblioteca…')
  const frames = () => page.locator('.loader-frames svg').evaluateAll(items => items.map(item => {
    const { opacity, animationName } = getComputedStyle(item)
    return { opacity, animationName }
  }))
  expect(await frames()).toEqual(['0', '1', '0'].map(opacity => ({ opacity, animationName: 'none' })))
  await page.emulateMedia({ reducedMotion: 'no-preference' })
  expect((await frames()).map(frame => frame.animationName)).toEqual(Array(3).fill('loader-frame'))
  release()
  await expect(page.getByRole('button', { name: 'Por que este livro?' })).toBeVisible()
})

test('genre step says how many genres are still missing', async ({ page }) => {
  await openLibrary(page)
  const hint = page.locator('[aria-live="polite"]')
  await expect(hint).toHaveText('Escolha pelo menos 3 gêneros')
  for (const [name, text] of [
    ['Ficção científica', 'Escolha mais 2 gêneros'],
    ['Fantasia', 'Escolha mais 1 gênero'],
    ['Aventura', 'Pronto, você já pode continuar'],
    ['Terror', 'Pronto, você já pode continuar'],
  ]) {
    await page.getByRole('checkbox', { name }).press('Space')
    await expect(hint).toHaveText(text)
  }
})

test('genre editing from the profile says when it can be saved', async ({ page }) => {
  await openLibrary(page, { saved: ['Science Fiction', 'Fantasy', 'Horror'] })
  await page.getByRole('button', { name: 'Perfil' }).click()
  await page.getByRole('button', { name: 'Editar gêneros' }).click()
  await expect(page.locator('[aria-live="polite"]')).toHaveText('Pronto, você já pode salvar')
})

test('read step truncates long titles and keeps the full accessible name', async ({ page }) => {
  const title = 'Um título extraordinariamente comprido para uma coluna estreita'
  await page.setViewportSize({ width: 390, height: 844 })
  await openLibrary(page, { title })
  await page.getByRole('button', { name: /^Pular/ }).click()
  await expect(page.getByRole('checkbox', { name: title, exact: true })).toBeAttached()
  const label = page.locator('.read-title')
  expect(await label.evaluate(element => element.scrollWidth > element.clientWidth)).toBe(true)
  const cover = (await page.locator('.read-choice .cover').boundingBox())!
  expect((await label.boundingBox())!.y).toBeGreaterThanOrEqual(cover.y + cover.height)
})

for (const viewport of [{ width: 390, height: 844 }, { width: 1440, height: 900 }]) {
  for (const colorScheme of ['light', 'dark'] as const) {
    test(`entry, home and reason dialog pass axe at ${viewport.width}px in ${colorScheme} mode`, async ({ page }) => {
      const violations = async () => (await new AxeBuilder({ page }).analyze()).violations
      await page.setViewportSize(viewport)
      await page.emulateMedia({ colorScheme })
      await page.goto('/')
      await expect(page.getByRole('heading', { name: 'Entrar' })).toBeVisible()
      await expect(page.locator('html')).toHaveAttribute('data-theme', colorScheme)
      expect(await violations()).toEqual([])
      await openLibrary(page, { saved: ['Science Fiction', 'Fantasy', 'Horror'] })
      const why = page.getByRole('button', { name: 'Por que este livro?' })
      await expect(why).toBeVisible()
      expect(await violations()).toEqual([])
      await why.click()
      await expect(page.getByRole('heading', { name: 'Gêneros em comum' })).toBeVisible()
      expect(await violations()).toEqual([])
    })
  }
}

for (const id of ['button--danger', 'logo--default', 'logo--on-brand', 'booklink--one-genre', 'booklink--long-title', 'loader--default']) {
  test(`Storybook ${id} passes accessibility audit`, async ({ page }) => {
    await openStory(page, id)
    // BookLink has an h3 because it lives under the dialog's h2, which the story does not render.
    const audit = new AxeBuilder({ page }).include('#storybook-root')
    if (id.startsWith('booklink')) audit.disableRules('heading-order')
    expect((await audit.analyze()).violations).toEqual([])
  })
}

for (const step of ['genres', 'books']) {
  test(`skip button keeps the space between its words in the ${step} step`, async ({ page }) => {
    await page.setViewportSize({ width: 1440, height: 900 })
    await openLibrary(page)
    const skip = page.getByRole('button', { name: 'Pular por agora' })
    if (step === 'books') await skip.click()
    await expect(page.getByRole('heading', { name: step === 'books' ? 'Quais você já leu?' : 'Do que você gosta de ler?' })).toBeVisible()
    const gap = await skip.evaluate(button => {
      const word = document.createRange()
      word.selectNodeContents(button.firstChild!)
      return button.querySelector('.desktop-only')!.getBoundingClientRect().left - word.getBoundingClientRect().right
    })
    expect(gap).toBeGreaterThan(2)
  })
}

for (const colorScheme of ['light', 'dark'] as const) {
  test(`reading error passes axe in ${colorScheme} mode`, async ({ page }) => {
    await page.emulateMedia({ colorScheme })
    await openLibrary(page, { saved: ['Science Fiction', 'Fantasy', 'Horror'] })
    await page.route('**/readings', route => route.fulfill({ status: 500, json: {} }))
    await page.getByRole('button', { name: 'Ver livro' }).click()
    await expect(page.locator('.reading-card').getByRole('alert')).toBeVisible()
    expect((await new AxeBuilder({ page }).analyze()).violations).toEqual([])
  })
}

for (const colorScheme of ['light', 'dark'] as const) {
  test(`deleting a reading uses the destructive button in ${colorScheme} mode`, async ({ page }) => {
    await page.emulateMedia({ colorScheme })
    await openLibrary(page, { saved: ['Science Fiction', 'Fantasy', 'Horror'] })
    await page.route('**/readings', route => route.fulfill({ json: [
      { id: 'reading-1', readingNumber: 1, status: 'COMPLETED', currentPage: 400, pageCount: 400, targetEndDate: null },
    ] }))
    await page.getByRole('button', { name: 'Ver livro' }).click()
    await page.getByRole('button', { name: 'Excluir 1ª leitura' }).click()
    const confirm = page.getByRole('dialog').getByRole('button', { name: 'Excluir leitura' })
    await expect(confirm).toHaveClass(/\bdanger\b/)
    expect((await new AxeBuilder({ page }).include('dialog').analyze()).violations).toEqual([])
    await confirm.hover()
    expect((await new AxeBuilder({ page }).include('dialog').analyze()).violations).toEqual([])
  })
}

test('editing an earlier reading loads its own review and preserves it on failed saves', async ({ page }) => {
  await openLibrary(page, { saved: ['Fantasy', 'Adventure', 'Science Fiction'] })
  let attempts = 0
  await page.route('**/fixture-book/readings', route => route.fulfill({ json: [2, 1].map(n => ({
    id: 'read-' + n, readingNumber: n, status: 'COMPLETED', currentPage: 400, pageCount: 400,
  })) }))
  await page.route('**/engagement/readings/read-1/rating?bookId=fixture-book', async route => {
    if (route.request().method() === 'GET') return route.fulfill({ json: { stars: 3, review: 'Primeira' } })
    expect(route.request().method()).toBe('PUT')
    expect(route.request().postDataJSON()).toEqual({ stars: 3, review: 'Primeira revisão' })
    await route.fulfill({ status: ++attempts === 1 ? 503 : 200, json: {} })
  })
  await page.getByRole('button', { name: 'Ver livro' }).press('Enter')
  await page.getByRole('button', { name: 'Avaliar 1ª leitura' }).press('Enter')
  const review = page.getByLabel('Resenha (opcional)')
  await expect(review).toHaveValue('Primeira')
  await review.fill('Primeira revisão')
  const submit = page.getByRole('button', { name: 'Salvar avaliação' })
  await submit.press('Enter')
  await expect(page.getByRole('alert')).toBeVisible()
  await expect(review).toHaveValue('Primeira revisão')
  await submit.press('Enter')
  await expect(page.getByRole('status')).toHaveText('Avaliação enviada.')
})

test('profile statistics send the local calendar and expose accessible daily values', async ({ page }) => {
  await openLibrary(page, { saved: ['Fantasy'] })
  await page.route('**/me/reading-stats?*', async route => {
    const query = new URL(route.request().url()).searchParams
    expect(query.get('tz')).toBe(await page.evaluate(() => Intl.DateTimeFormat().resolvedOptions().timeZone))
    expect(query.get('period')).toBe('month')
    await route.fulfill({ json: { pages: 25, change: 4, readingDays: 1, streak: 1, completedBooks: 0,
      genres: [{ name: 'Fantasy', pages: 25 }], series: [{ date: '2026-12-01', pages: 25 }] } })
  })
  await page.getByRole('button', { name: 'Perfil' }).press('Enter')
  await page.getByRole('button', { name: 'Este mês' }).press('Enter')
  await expect(page.getByText('25 páginas')).toBeVisible()
  await page.getByText('Páginas por dia').press('Enter')
  await expect(page.locator('.summary-bar')).toContainText('25')
})
