const task = await taskSpace(3)
const page = task.page('p1')
await page.screenshot({ path: 'D:/ProjectsX/stu_system/docs/evidence/stage5/role-state/qa22-admin-semester-trend-synthetic-2026-12-10.png', fullPage: true })
const viewport = await page.evaluate(() => ({
  width: window.innerWidth,
  height: window.innerHeight,
  documentWidth: document.documentElement.scrollWidth,
  documentHeight: document.documentElement.scrollHeight,
  trendRows: [...document.querySelectorAll('.overview-term-trend tbody tr')].map(row => row.innerText),
}))
await page.evaluate(() => document.querySelector('[aria-label="刷新概览"]')?.focus())
await page.keyboard.press('Tab')
const keyboard = await page.evaluate(() => ({
  focusedName: document.activeElement?.getAttribute('aria-label') || document.activeElement?.innerText?.trim(),
  focusVisible: document.activeElement ? getComputedStyle(document.activeElement).outlineStyle !== 'none' || getComputedStyle(document.activeElement).boxShadow !== 'none' : false,
}))
console.log({ taskSpaceId: task.spaceId, viewport, keyboard })
