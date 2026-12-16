const task = await taskSpace("QA-22 ADMIN student-maintenance long-text error")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const longError = '合成学生档案校验未通过：请核对学号格式、姓名字段长度、性别选项、所属学院与班级匹配关系。修改尚未保存，请检查各项必填信息及数据范围后再重试；如问题持续存在，请联系学生管理支持人员并提供错误编号 QA-STUDENT-UPDATE-VALIDATION-RETRY。'.repeat(2)

await page.goto("http://127.0.0.1:5198/")
await page.cdp("Emulation.setDeviceMetricsOverride", { width: 1348, height: 663, deviceScaleFactor: 1, mobile: false })
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-ADMIN")
  localStorage.setItem("user", JSON.stringify({ id: 9901, username: "qa-admin-trend", realName: "合成管理员", role: "ADMIN", mustChangePassword: false }))
  localStorage.setItem("ai-summary-enabled:9901", "false")
})
await page.reload()
await page.waitForSelector("loc=role:button[name='学生档案']", { state: "visible", timeout: 10000 })
await page.fetch("/api/v1/__qa/long-catalog-text", { method: "POST" })
await page.click("loc=role:button[name='学生档案']")
await page.waitForFunction(() => [...document.querySelectorAll(".table-panel tbody tr")].some(row => row.innerText.includes("合成学生姓名长度边界检查样例")), undefined, { timeout: 10000 })
await page.waitForSelector(".table-panel tbody tr:first-child button:nth-of-type(2)", { state: "visible", timeout: 5000 })
const before = await page.evaluate(() => ({
  viewport: { width: innerWidth, height: innerHeight },
  rootWidth: document.documentElement.scrollWidth,
  row: [...document.querySelectorAll(".table-panel tbody tr")].find(row => row.innerText.includes("合成学生姓名长度边界检查样例"))?.innerText,
}))
if (before.rootWidth > before.viewport.width + 1) throw new Error(`Student directory page overflowed before dialog: ${JSON.stringify(before)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-admin-student-maintenance-long-row-1348x663-2026-12-13.png` })
await page.click(".table-panel tbody tr:first-child button:nth-of-type(2)")
await page.waitForSelector(".student-admin-dialog", { state: "visible", timeout: 10000 })
await page.waitForFunction(() => !document.querySelector(".student-admin-dialog .el-loading-mask"), undefined, { timeout: 10000 })
const dialog = await page.evaluate(() => {
  const root = document.documentElement
  const panel = document.querySelector(".student-admin-dialog")
  return {
    rootWidth: root.scrollWidth,
    viewportWidth: innerWidth,
    dialog: panel?.getBoundingClientRect().toJSON(),
    clientWidth: panel?.clientWidth,
    scrollWidth: panel?.scrollWidth,
    inputs: [...document.querySelectorAll(".student-admin-dialog input")].map(input => ({ valueLength: input.value.length, rect: input.getBoundingClientRect().toJSON() })),
  }
})
if (dialog.rootWidth > dialog.viewportWidth + 1 || dialog.scrollWidth > dialog.clientWidth + 2 || dialog.inputs.some(input => input.rect.left < dialog.dialog.left || input.rect.right > dialog.dialog.right)) {
  throw new Error(`Student maintenance dialog long-field overflow: ${JSON.stringify(dialog)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-admin-student-maintenance-long-dialog-1348x663-2026-12-13.png` })

await page.fetch("/api/v1/__qa/student-update-long-error", { method: "POST" })
await page.click(".student-admin-dialog .student-admin-actions button")
await page.waitForFunction(text => document.querySelector(".student-admin-error[role='alert']")?.innerText === text, longError, { timeout: 5000 })
const inlineError = await page.evaluate(() => {
  const node = document.querySelector(".student-admin-error[role='alert']")
  const overlay = [...document.querySelectorAll(".el-overlay-dialog")].find(element => element.getBoundingClientRect().width > 0)
  const body = document.querySelector(".student-admin-dialog .el-dialog__body")
  const rect = element => element?.getBoundingClientRect().toJSON()
  return {
    text: node?.innerText,
    rootWidth: document.documentElement.scrollWidth,
    viewportWidth: innerWidth,
    alert: rect(node),
    textHeight: node?.scrollHeight,
    textClientHeight: node?.clientHeight,
    dialog: rect(document.querySelector(".student-admin-dialog")),
    overlayClientHeight: overlay?.clientHeight,
    overlayScrollHeight: overlay?.scrollHeight,
    overlayOverflowY: overlay ? getComputedStyle(overlay).overflowY : "",
    bodyClientHeight: body?.clientHeight,
    bodyScrollHeight: body?.scrollHeight,
    bodyOverflowY: body ? getComputedStyle(body).overflowY : "",
    saveButton: rect(document.querySelector(".student-admin-dialog .student-admin-actions button")),
    toastCount: document.querySelectorAll(".toast-card").length,
    values: [...document.querySelectorAll(".student-admin-dialog input")].map(input => input.value),
  }
})
if (inlineError.text !== longError || inlineError.rootWidth > inlineError.viewportWidth + 1 || inlineError.textHeight > inlineError.textClientHeight + 1 ||
    inlineError.alert.bottom > inlineError.saveButton.top || inlineError.toastCount || !inlineError.values.some(value => value.startsWith("合成学生姓名长度边界检查样例")) ||
    inlineError.overlayClientHeight <= 0) {
  throw new Error(`Student maintenance inline error layout/state invalid: ${JSON.stringify(inlineError)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-admin-student-maintenance-long-error-1348x663-2026-12-13.png` })
const verticalScroll = await page.evaluate(() => {
  const overlay = [...document.querySelectorAll(".el-overlay-dialog")].find(element => element.getBoundingClientRect().width > 0)
  return { clientHeight: overlay?.clientHeight, scrollHeight: overlay?.scrollHeight, maxScroll: (overlay?.scrollHeight || 0) - (overlay?.clientHeight || 0) }
})
if (!verticalScroll.clientHeight) throw new Error(`Long maintenance dialog overlay is not measurable: ${JSON.stringify(verticalScroll)}`)
await page.evaluate(() => {
  const overlay = [...document.querySelectorAll(".el-overlay-dialog")].find(element => element.getBoundingClientRect().width > 0)
  if (overlay) overlay.scrollTop = overlay.scrollHeight
})
await page.waitForTimeout(150)
const scrolledBottom = await page.evaluate(() => ({
  overlayScrollTop: [...document.querySelectorAll(".el-overlay-dialog")].find(element => element.getBoundingClientRect().width > 0)?.scrollTop,
  deleteButton: document.querySelector(".student-admin-danger button")?.getBoundingClientRect().toJSON(),
  viewportHeight: innerHeight,
}))
await page.screenshot({ path: `${evidenceDir}/qa22-admin-student-maintenance-long-error-scroll-bottom-1348x663-2026-12-13.png` })
await page.press("body", "Escape")
await page.waitForSelector(".student-admin-dialog", { state: "hidden", timeout: 5000 })
const closed = await page.evaluate(() => ({
  focus: document.activeElement?.innerText.trim(),
  focusVisible: document.activeElement?.matches(":focus-visible"),
  outline: getComputedStyle(document.activeElement).outline,
}))
console.log(JSON.stringify({ taskSpaceId: task.spaceId, before, dialog, inlineError, verticalScroll, scrolledBottom, closed }, null, 2))
