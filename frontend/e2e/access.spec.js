import { test, expect } from '@playwright/test'

test('root, retired demo, and integrations redirect a guest to sign-in', async ({ page }) => {
  await page.route('**/api/auth/refresh', (route) => route.fulfill({ status: 401, json: { error: 'Authentication required' } }))
  for (const path of ['/', '/demo', '/integrations']) {
    await page.goto(path)
    await expect(page).toHaveURL(/\/login$/)
    await expect(page.getByRole('heading', { name: 'Sign in' })).toBeVisible()
  }
  await page.getByRole('link', { name: 'Accept invitation' }).click()
  await expect(page).toHaveURL(/\/register$/)
  await expect(page.getByRole('textbox', { name: /Invitation code/ })).toBeVisible()
})
