const task = await taskSpace("QA-22 ADMIN account-detail long text")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"

await page.goto("http://127.0.0.1:5198/")
await page.cdp("Emulation.setDeviceMetricsOverride", { width: 1348, height: 663, deviceScaleFactor: 1, mobile: false })
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-ADMIN")
  localStorage.setItem("user", JSON.stringify({ id: 9901, username: "qa-admin-trend", realName: "合成管理员", role: "ADMIN", mustChangePassword: false }))
  localStorage.setItem("ai-summary-enabled:9901", "false")
})
await page.reload()
await page.waitForSelector("loc=role:button[name='账户']", { state: "visible", timeout: 10000 })
await page.fetch("/api/v1/__qa/long-account-text", { method: "POST" })
await page.click("loc=role:button[name='账户']")
await page.waitForFunction(() => document.querySelector(".account-table-scroll tbody tr")?.innerText.includes("VERY-LONG-2026-ADMIN"), undefined, { timeout: 10000 })
await page.click("loc=role:button[name='详情 / 编辑']")
await page.waitForSelector(".account-lifecycle", { state: "visible", timeout: 10000 })
await page.waitForFunction(() => document.querySelector(".account-lifecycle__grid dt")?.innerText === "学号 / 工号", undefined, { timeout: 5000 })
const dialog = await page.evaluate(() => {
  const content = document.querySelector(".account-lifecycle")
  const outerDialog = document.querySelector(".el-dialog")
  return {
    viewport: { width: innerWidth, height: innerHeight },
    rootWidth: document.documentElement.scrollWidth,
    accountId: document.querySelector(".account-lifecycle h2")?.innerText,
    dialogRect: outerDialog?.getBoundingClientRect().toJSON(),
    dialogClient: outerDialog?.clientWidth,
    dialogScroll: outerDialog?.scrollWidth,
    contentRect: content?.getBoundingClientRect().toJSON(),
    contentClient: content?.clientWidth,
    contentScroll: content?.scrollWidth,
    fields: [...document.querySelectorAll(".account-lifecycle__field")].map(field => {
      const value = field.querySelector("dd")
      const label = field.querySelector("dt")?.innerText
      return { label, text: value?.innerText, rect: value?.getBoundingClientRect().toJSON(), scrollWidth: value?.scrollWidth, clientWidth: value?.clientWidth }
    }),
    actions: [...document.querySelectorAll(".account-lifecycle__actions button")].map(button => ({ text: button.innerText.trim(), rect: button.getBoundingClientRect().toJSON() })),
  }
})
if (dialog.rootWidth > dialog.viewport.width + 1 || dialog.dialogScroll > dialog.dialogClient + 2 || dialog.contentScroll > dialog.contentClient + 2 ||
    !dialog.fields.some(field => field.label === "学号 / 工号" && field.text.includes("VERY-LONG-2026-ADMIN-899")) ||
    !dialog.fields.some(field => field.label === "用户名" && field.text.includes("long-suffix-899")) ||
    !dialog.actions.some(action => action.text === "编辑资料" && action.rect.right <= dialog.dialogRect.right)) {
  throw new Error(`Account-detail dialog long text/layout failed: ${JSON.stringify(dialog)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-admin-account-detail-long-text-1348x663-2026-12-13.png` })
const scrollState = await page.evaluate(() => {
  const overlay = [...document.querySelectorAll(".el-overlay-dialog")].find(node => node.getBoundingClientRect().width > 0)
  return { clientHeight: overlay?.clientHeight, scrollHeight: overlay?.scrollHeight, overflowY: overlay ? getComputedStyle(overlay).overflowY : "" }
})
if (scrollState.scrollHeight <= scrollState.clientHeight || !["auto", "scroll"].includes(scrollState.overflowY)) {
  throw new Error(`Account lifecycle overlay does not allow reaching lower controls: ${JSON.stringify(scrollState)}`)
}
await page.evaluate(() => {
  const overlay = [...document.querySelectorAll(".el-overlay-dialog")].find(node => node.getBoundingClientRect().width > 0)
  if (overlay) overlay.scrollTop = overlay.scrollHeight
})
await page.waitForFunction(() => {
  const button = [...document.querySelectorAll(".account-lifecycle__button")].find(node => node.innerText.trim() === "重置密码")
  const rect = button?.getBoundingClientRect()
  return Boolean(rect && rect.top >= 0 && rect.bottom <= innerHeight)
}, undefined, { timeout: 5000 })
const bottomAction = await page.evaluate(() => ({
  scrollTop: [...document.querySelectorAll(".el-overlay-dialog")].find(node => node.getBoundingClientRect().width > 0)?.scrollTop,
  button: [...document.querySelectorAll(".account-lifecycle__button")].find(node => node.innerText.trim() === "重置密码")?.getBoundingClientRect().toJSON(),
}))
await page.screenshot({ path: `${evidenceDir}/qa22-admin-account-detail-long-text-bottom-actions-1348x663-2026-12-13.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, dialog, scrollState, bottomAction }, null, 2))
