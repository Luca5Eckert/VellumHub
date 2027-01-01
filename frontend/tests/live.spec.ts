import { expect, test } from '@playwright/test'
import { randomUUID } from 'node:crypto'

test('disposable Compose: PKCE, onboarding, real book, reading and review', async ({ page, request }) => {
  test.skip(process.env.VELLUM_LIVE !== '1', 'Requires the isolated Compose fixture')
  test.setTimeout(120_000)
  const email = randomUUID() + '@example.invalid'
  const password = randomUUID() + 'Aa7!'
  const response = await request.post('http://127.0.0.1:9000/v1/identity/register', {
    data: { name: 'Web Reader', email, password },
  })
  expect(response.status()).toBe(201)
  await page.goto('/')
  await page.getByRole('button', { name: 'Entrar' }).press('Enter')
  await page.locator('input[name=username]').fill(email)
  await page.locator('input[name=password]').fill(password)
  await page.locator('input[name=password]').press('Enter')
  await expect(page.getByRole('heading', { name: 'Do que você gosta de ler?' })).toBeVisible({ timeout: 25000 })
  for (const i of [0, 1, 2]) await page.getByRole('checkbox').nth(i).press('Space')
  await page.getByRole('button', { name: 'Continuar' }).press('Enter')
  await expect(page.getByRole('heading', { name: 'Quais você já leu?' })).toBeVisible()
  await page.getByRole('button', { name: /Pular/ }).press('Enter')
  await page.getByRole('button', { name: 'Ver livro' }).press('Enter', { timeout: 20000 })
  await expect(page.getByRole('heading', { name: 'O mapa do vento' })).toBeVisible()
  await page.getByRole('button', { name: 'Iniciar leitura' }).press('Enter')
  await page.getByRole('dialog').getByRole('button', { name: 'Iniciar leitura' }).press('Enter')
  await page.getByRole('button', { name: 'Atualizar progresso' }).press('Enter')
  await page.getByLabel('Página atual').fill('42')
  await page.getByRole('button', { name: 'Salvar progresso' }).press('Enter')
  await expect(page.getByRole('status')).toHaveText('Progresso atualizado.')
  await page.getByRole('button', { name: 'Avaliar 1ª leitura' }).press('Enter')
  await page.getByLabel('Resenha (opcional)').fill('Uma leitura de teste')
  await page.getByRole('button', { name: 'Salvar avaliação' }).press('Enter')
  await expect(page.getByRole('status')).toHaveText('Avaliação enviada.')
  await page.reload()
  await page.getByRole('button', { name: 'Abrir leitura' }).press('Enter')
  await expect(page.getByText(/Página 42 de/)).toBeVisible()
  await page.getByRole('button', { name: 'Avaliar 1ª leitura' }).press('Enter')
  await expect(page.getByLabel('Resenha (opcional)')).toHaveValue('Uma leitura de teste')
  await page.keyboard.press('Escape')
  await page.getByRole('button', { name: 'Perfil' }).press('Enter')
  await expect(async () => {
    await page.getByRole('button', { name: 'Este mês' }).click()
    await expect(page.getByText('42 páginas')).toBeVisible({ timeout: 2000 })
  }).toPass({ timeout: 30000 })
})
