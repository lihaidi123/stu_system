const SPACE_ID = 13
const task = await taskSpace(SPACE_ID)
const page = task.page('p2')
const receipt = await page.click('css=button:has-text("逻辑删除")', { label: '点击逻辑删除' })
console.log({ receipt })
if (receipt?.dialog) await page.acceptDialog()
await page.waitForTimeout(1200)
console.log({ url: await page.url() })
console.log(await page.snapshot())
