import { test, expect } from '@playwright/test'

test('landing page renders', async ({ page }) => {
  await page.goto('/')
  await expect(page.getByText(/Monitor your critical APIs/i)).toBeVisible()
})

