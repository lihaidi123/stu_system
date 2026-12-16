const spaceName = "QA-22 ADMIN teaching catalog create conflict"
const existing = (await listTaskSpaces()).find(space => space.name === spaceName && space.ownership === "agent")
const task = existing ? await taskSpace(existing.id) : await taskSpace(spaceName)
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
await page.goto("http://127.0.0.1:5198")
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-ADMIN")
  localStorage.setItem("user", JSON.stringify({ id: 9901, username: "qa-admin-catalog-conflict", realName: "合成管理员", role: "ADMIN" }))
})
await page.reload()
await page.waitForSelector("loc=role:button[name='教学资料']", { state: "visible", timeout: 10000 })
await page.click("loc=role:button[name='教学资料']")
await page.waitForFunction(() => [...document.querySelectorAll(".foundation-directory .el-table__body tbody tr")].filter(row => row.innerText.trim()).length === 4, undefined, { timeout: 10000 })
const rowsBefore = await page.evaluate(() => [...document.querySelectorAll(".foundation-directory .el-table__body tbody tr")].filter(row => row.innerText.trim()).map(row => row.innerText))
await page.click("loc=role:button[name='新增学期']")
await page.waitForSelector(".el-dialog.foundation-dialog", { state: "visible", timeout: 5000 })
await page.fill('.foundation-dialog input[placeholder="如 2026-FALL"]', "SYN-2026-TERM-CONFLICT")
await page.fill('.foundation-dialog input[placeholder="学期名称"]', "合成冲突学期")
await page.fill('.foundation-dialog input[placeholder="2026-2027"]', "2026-2027")
await page.click(".el-dialog.foundation-dialog .el-button--primary")
await page.waitForSelector("text=合成目录冲突，未保存", { state: "visible", timeout: 10000 })
const conflict = await page.evaluate(() => ({
  message: [...document.querySelectorAll(".toast-card[role='alert']")].map(node => node.innerText).at(-1),
  dialogVisible: [...document.querySelectorAll(".el-dialog.foundation-dialog")].some(node => { const rect=node.getBoundingClientRect(); return rect.width>0 && rect.height>0 }),
  inputs: [...document.querySelectorAll(".el-dialog.foundation-dialog input")].map(input => input.value),
  rows: [...document.querySelectorAll(".foundation-directory .el-table__body tbody tr")].filter(row => row.innerText.trim()).map(row => row.innerText),
  viewport: { width: innerWidth, height: innerHeight },
}))
if (!conflict.message.includes("合成目录冲突") || !conflict.dialogVisible || !conflict.inputs.includes("SYN-2026-TERM-CONFLICT") || !conflict.inputs.includes("合成冲突学期") || JSON.stringify(conflict.rows) !== JSON.stringify(rowsBefore)) throw new Error(`Catalog create conflict state mismatch: ${JSON.stringify({ rowsBefore, conflict })}`)
await page.screenshot({ path: `${evidenceDir}/qa22-admin-catalog-term-conflict-2026-12-12.png` })
console.log(JSON.stringify({ taskSpaceId:task.spaceId, rowsBefore, conflict }, null, 2))
