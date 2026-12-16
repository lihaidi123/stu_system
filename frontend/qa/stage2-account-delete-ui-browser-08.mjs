const task = await taskSpace(11)
const page = task.page('p2')
const screenshot = await page.screenshot({ path: 'D:/ProjectsX/stu_system/docs/evidence/stage2/real-ui/account-delete-before-submit-2026-12-13.png', fullPage: true })
console.log({ screenshot, snapshot: await page.snapshot({ scope: 'full_page' }) })
