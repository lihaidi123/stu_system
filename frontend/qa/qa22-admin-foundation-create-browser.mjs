const spaceName = "QA-22 synthetic ADMIN foundation create forms"
const existingSpace = (await listTaskSpaces()).find(space => space.name === spaceName && space.ownership === "agent")
const task = existingSpace ? await taskSpace(existingSpace.id) : await taskSpace(spaceName)
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const createForms = [
  { button: "新增学院", message: "学院名称不能为空", screenshot: "qa22-admin-foundation-department-required-2026-12-12.png" },
  { button: "新增班级", message: "班级名称不能为空", screenshot: "qa22-admin-foundation-class-required-2026-12-12.png" },
  { button: "新增课程", message: "课程名称不能为空", screenshot: "qa22-admin-foundation-course-required-2026-12-12.png" },
  { button: "新增学期", message: "学期编码不能为空", screenshot: "qa22-admin-foundation-term-required-2026-12-12.png" },
]
const validations = []

await page.goto("http://127.0.0.1:5198")
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-ADMIN")
  localStorage.setItem("user", JSON.stringify({ id: 9901, username: "qa-admin-trend", realName: "合成管理员", role: "ADMIN" }))
  localStorage.setItem("ai-summary-enabled:9901", "false")
})
await page.reload()
await page.waitForSelector("loc=role:button[name='教学资料']", { state: "visible", timeout: 10000 })
await page.click("loc=role:button[name='教学资料']")
await page.waitForFunction(() => [...document.querySelectorAll(".foundation-directory .el-table__body tbody tr")].filter(row => row.innerText.trim()).length === 4, undefined, { timeout: 10000 })

for (const item of createForms) {
  const beforeCount = await page.evaluate(() => [...document.querySelectorAll(".foundation-directory .el-table__body tbody tr")].filter(row => row.innerText.trim()).length)
  await page.click(`loc=role:button[name='${item.button}']`)
  await page.waitForSelector(".el-dialog.foundation-dialog", { state: "visible", timeout: 5000 })
  await page.click(".el-dialog.foundation-dialog .el-button--primary")
  await page.waitForSelector(`text=${item.message}`, { state: "visible", timeout: 10000 })
  const result = await page.evaluate(() => ({
    visible: [...document.querySelectorAll(".el-dialog.foundation-dialog")].some(dialog => {
      const rect = dialog.getBoundingClientRect()
      return rect.width > 0 && rect.height > 0 && getComputedStyle(dialog.closest(".el-overlay")).display !== "none"
    }),
    toast: [...document.querySelectorAll(".toast-card[role='alert']")].map(node => node.innerText).at(-1),
    directoryRows: [...document.querySelectorAll(".foundation-directory .el-table__body tbody tr")].filter(row => row.innerText.trim()).length,
    inputs: [...document.querySelectorAll(".foundation-dialog input")].map(input => input.value),
  }))
  if (!result.visible || result.directoryRows !== beforeCount || !result.toast.includes(item.message)) throw new Error(`${item.button} required-fields rejection failed: ${JSON.stringify(result)}`)
  await page.screenshot({ path: `${evidenceDir}/${item.screenshot}` })
  validations.push({ button: item.button, ...result })
  await page.click(".el-dialog.foundation-dialog .el-button:not(.el-button--primary)")
  await page.waitForFunction(() => ![...document.querySelectorAll(".el-dialog.foundation-dialog")].some(dialog => dialog.getBoundingClientRect().width > 0), undefined, { timeout: 5000 })
}

await page.waitForFunction(() => document.querySelectorAll(".toast-card").length === 0, undefined, { timeout: 10000 })
const departmentTrigger = "loc=role:button[name='新增学院']"
await page.click(departmentTrigger)
await page.waitForSelector(".el-dialog.foundation-dialog", { state: "visible", timeout: 5000 })
await page.waitForFunction(() => Number(getComputedStyle(document.querySelector(".el-dialog.foundation-dialog")).opacity) > 0.99, undefined, { timeout: 5000 })
await page.keyboard.press("Tab")
await page.keyboard.press("Tab")
await page.keyboard.press("Tab")
await page.keyboard.press("Tab")
const keyboard = await page.evaluate(() => ({
  activeText: document.activeElement.innerText?.trim(),
  inDialog: Boolean(document.activeElement.closest(".el-dialog.foundation-dialog")),
  outline: getComputedStyle(document.activeElement).outline,
}))
if (!keyboard.inDialog || keyboard.activeText !== "保存" || !keyboard.outline.includes("solid")) throw new Error(`Foundation dialog keyboard cycle failed: ${JSON.stringify(keyboard)}`)
await page.keyboard.press("Tab")
const wrappedAfterSave = await page.evaluate(() => Boolean(document.activeElement.closest(".el-dialog.foundation-dialog")))
if (!wrappedAfterSave) throw new Error("Tab from Save escaped the foundation dialog")
await page.keyboard.press("Shift+Tab")
const wrappedBeforeSave = await page.evaluate(() => document.activeElement.innerText.trim() === "保存" && Boolean(document.activeElement.closest(".el-dialog.foundation-dialog")))
if (!wrappedBeforeSave) throw new Error("Shift+Tab did not cycle back to Save inside the foundation dialog")
await page.screenshot({ path: `${evidenceDir}/qa22-admin-foundation-dialog-keyboard-save-2026-12-12.png` })
await page.keyboard.press("Escape")
await page.waitForFunction(() => ![...document.querySelectorAll(".el-dialog.foundation-dialog")].some(dialog => dialog.getBoundingClientRect().width > 0), undefined, { timeout: 5000 })
const focusReturn = await page.evaluate(() => ({
  text: document.activeElement.innerText?.trim(),
  trigger: document.activeElement.getAttribute("aria-label") || document.activeElement.innerText?.trim(),
  outline: getComputedStyle(document.activeElement).outline,
}))
if (focusReturn.trigger !== "新增学院" || !focusReturn.outline.includes("solid")) throw new Error(`Foundation dialog Escape did not return visible focus: ${JSON.stringify(focusReturn)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-admin-foundation-dialog-escape-return-2026-12-12.png` })

console.log(JSON.stringify({ taskSpaceId: task.spaceId, validations, keyboard, focusReturn }, null, 2))

