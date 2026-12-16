const SPACE_ID = 13
const task = await taskSpace(SPACE_ID)
const page = task.page('p2')
const path = await page.screenshot({ path: 'C:/ProjectsX/stu_system/docs/evidence/account-delete-debug/after-bound-delete.png' })
console.log({ path })
