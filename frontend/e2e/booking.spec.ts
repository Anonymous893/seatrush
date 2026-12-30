import { expect, test, type Page } from '@playwright/test'

async function holdTwoSeats(page: Page) {
  await page.goto('/')
  await page.getByRole('link', { name: 'Velvet Static' }).click()
  await expect(page.getByTestId('live')).toContainText('Live')
  await page.getByRole('button', { name: 'Find best seats' }).click()
  await page.getByRole('button', { name: 'Hold seats and check out' }).click()
  await expect(page.getByRole('heading', { name: 'Check out' })).toBeVisible()
}

test('buys tickets after a declined card, then admits a guest once', async ({ page }) => {
  await holdTwoSeats(page)
  await page.getByText('Visa ending 0002').click()
  await page.getByRole('button', { name: /^Pay/ }).click()
  await expect(page.getByRole('alert')).toContainText('declined')

  await page.getByText('Visa ending 4242').click()
  await page.getByRole('button', { name: /^Pay/ }).click()
  await expect(page.getByRole('heading', { name: "You're going" })).toBeVisible()
  await expect(page.getByText('Admit one')).toHaveCount(2)

  const code = await page.evaluate(
    () => JSON.parse(sessionStorage.getItem('seatrush-demo')!).bookings[0].seats[0].ticketCode as string,
  )
  await page.getByRole('link', { name: 'Organizer' }).click()
  await page.getByRole('link', { name: 'Check in guests' }).click()
  const input = page.getByLabel('Ticket code')
  await input.fill(code)
  await input.press('Enter')
  await expect(page.getByText('Welcome, Demo Guest')).toBeVisible()
  await input.fill(code)
  await input.press('Enter')
  await expect(page.getByText('Do not admit')).toBeVisible()
})

test('releasing a hold puts the seats back on sale', async ({ page }) => {
  await holdTwoSeats(page)
  await page.getByRole('button', { name: 'Release seats' }).click()
  await expect(page.getByRole('heading', { name: 'This booking was cancelled' })).toBeVisible()
})

test('seats can be picked with the keyboard alone', async ({ page }) => {
  await page.goto('/events/de300000-0000-4000-8000-000000000003')
  const seat = page.locator('[role=checkbox][tabindex="0"]')
  await seat.focus()
  await page.keyboard.press('Space')
  await expect(page.locator('[role=checkbox][aria-checked=true]')).toHaveCount(1)
  await page.keyboard.press('ArrowDown')
  await expect(page.locator('[role=checkbox]:focus')).toHaveAttribute('aria-checked', 'false')
})

test('search and category filters narrow the list', async ({ page }) => {
  await page.goto('/')
  await page.getByRole('button', { name: 'Comedy' }).click()
  await expect(page.getByRole('link', { name: 'Late Fees' })).toBeVisible()
  await expect(page.getByRole('link', { name: 'Velvet Static' })).toBeHidden()
  await page.getByLabel('Search events').fill('zzz')
  await expect(page.getByRole('heading', { name: 'No events match' })).toBeVisible()
  await page.getByRole('button', { name: 'Clear search' }).click()
  await expect(page.getByRole('link', { name: 'Velvet Static' })).toBeVisible()
})

test('an organizer creates an event and sees it on sale', async ({ page }) => {
  await page.goto('/organizer/events/new')
  await page.getByLabel('Name').fill('Rooftop Chess Open')
  await page.getByLabel('Description').fill('Bring a coat.')
  await page.getByLabel('Starts at').fill('2035-05-01T19:00')
  await page.getByRole('button', { name: 'Put on sale' }).click()
  await expect(page.getByRole('heading', { name: 'Rooftop Chess Open' })).toBeVisible()
  await expect(page.getByTestId('live')).toContainText('seats left')
})
