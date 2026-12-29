import process from 'node:process'
import { test, expect } from '@playwright/test'

// Opt-in smoke test for a seeded test workspace, with no saved storage state.
test('authenticated organization receives updates and can filter the reliability view', async ({ page }) => {
  const { ENGINE_USER, ENGINE_PASSWORD, ENGINE_ORG, ENGINE_PROJECT, ENGINE_ENVIRONMENT } = process.env
  test.skip(!ENGINE_USER || !ENGINE_PASSWORD || !ENGINE_ORG || !ENGINE_PROJECT || !ENGINE_ENVIRONMENT,
    'Requires a seeded local monitoring workspace')
  const select = async (name, value) => {
    await page.getByRole('combobox', { name }).first().click()
    await page.getByRole('option', { name: value, exact: true }).click()
  }
  await page.goto('/login')
  await page.locator('[autocomplete=username]').fill(ENGINE_USER)
  await page.locator('[autocomplete=current-password]').fill(ENGINE_PASSWORD)
  await page.getByRole('button', { name: 'Sign in', exact: true }).click()
  await page.waitForURL((url) => !url.pathname.endsWith('/login'))
  const events = page.waitForRequest((req) => new URL(req.url()).pathname.endsWith('/events'))
  await page.goto('/organizations')
  const stream = await events
  expect(new URL(stream.url()).search).toBe('')
  expect(Boolean((await stream.headerValue('authorization'))?.startsWith('Bearer '))).toBe(true)
  await select(/^Organization( |$)/, ENGINE_ORG)
  const panel = page.locator('section').filter({ has: page.getByRole('heading', { name: 'Reliability overview' }) }).last()
  await expect(panel.getByText('Live', { exact: true })).toBeVisible()
  await select(/Project filter/, ENGINE_PROJECT)
  await select(/Environment filter/, ENGINE_ENVIRONMENT)
  await select(/History range/, '15 minutes')
  await expect(panel.locator('.recharts-scatter-symbol').first()).toBeVisible()
  await expect(panel.getByText(/History covers [1-9]/)).toBeVisible()
})
