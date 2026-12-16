const spaceName = "QA-22 synthetic ADMIN catalog detail states"
const existingSpace = (await listTaskSpaces()).find(space => space.name === spaceName && space.ownership === "agent")
const task = existingSpace ? await taskSpace(existingSpace.id) : await taskSpace(spaceName)
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const firstCatalogEdit = "css=.foundation-directory button.el-button.is-link >> nth=0"
const visibleDialogCount = () => page.evaluate(() => [...document.querySelectorAll(".el-overlay")].filter(overlay => {
  const rect = overlay.getBoundingClientRect()
  return getComputedStyle(overlay).display !== "none" && rect.width > 0 && rect.height > 0 && Boolean(overlay.querySelector(".el-dialog"))
}).length)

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
await page.fetch("/api/v1/__qa/catalog-detail-failure", { method: "POST" })
await page.focus(firstCatalogEdit)
await page.click(firstCatalogEdit)
await page.waitForSelector("css=.toast-card[role='alert']", { state: "visible", timeout: 10000 })
await page.waitForFunction(() => [...document.querySelectorAll(".el-overlay")].every(overlay => {
  const rect = overlay.getBoundingClientRect()
  return getComputedStyle(overlay).display === "none" || rect.width === 0 || rect.height === 0
}), undefined, { timeout: 5000 })
const detailFailure = await page.evaluate(() => ({
  visibleDialogCount: [...document.querySelectorAll(".el-overlay")].filter(overlay => {
    const rect = overlay.getBoundingClientRect()
    return getComputedStyle(overlay).display !== "none" && rect.width > 0 && rect.height > 0 && Boolean(overlay.querySelector(".el-dialog"))
  }).length,
  toast: document.querySelector(".toast-card[role='alert']")?.innerText,
  directoryRows: [...document.querySelectorAll(".foundation-directory .el-table__body tbody tr")].filter(row => row.innerText.trim()).length,
  active: { tag: document.activeElement.tagName, text: document.activeElement.innerText?.trim(), className: document.activeElement.className },
}))
if (detailFailure.visibleDialogCount !== 0 || !detailFailure.toast.includes("合成目录详情暂时无法读取") || detailFailure.directoryRows !== 4) throw new Error(`Catalog detail error handling incorrect: ${JSON.stringify(detailFailure)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-admin-catalog-detail-failure-2026-12-12.png` })

await page.focus(firstCatalogEdit)
await page.click(firstCatalogEdit)
await page.waitForSelector(".el-dialog", { state: "visible", timeout: 10000 })
await page.waitForSelector("text=目录合成学院", { state: "visible", timeout: 10000 })
const detail = await page.evaluate(() => ({
  dialog: document.querySelector(".el-dialog")?.innerText,
  name: document.querySelector(".el-dialog input")?.value,
  saveDisabled: document.querySelector(".el-dialog .el-button--primary")?.disabled,
}))
if (!detail.dialog.includes("学院详情与维护") || detail.name !== "目录合成学院" || detail.saveDisabled) throw new Error(`Catalog detail did not load expected editable data: ${JSON.stringify(detail)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-admin-catalog-detail-loaded-2026-12-12.png` })

await page.fill(".el-dialog input", "")
await page.click(".el-dialog .el-button--primary")
await page.waitForSelector("text=资料名称不能为空", { state: "visible", timeout: 10000 })
const validation = await page.evaluate(() => ({
  dialogVisible: [...document.querySelectorAll(".el-dialog")].some(dialog => dialog.getClientRects().length > 0),
  name: document.querySelector(".el-dialog input")?.value,
  toast: [...document.querySelectorAll(".toast-card[role='alert']")].map(node => node.innerText).at(-1),
}))
if (!validation.dialogVisible || validation.name !== "" || !validation.toast.includes("资料名称不能为空")) throw new Error(`Catalog validation failure lost the dialog/draft: ${JSON.stringify(validation)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-admin-catalog-detail-validation-2026-12-12.png` })

await page.keyboard.press("Escape")
await page.waitForFunction(() => ![...document.querySelectorAll(".el-dialog")].some(dialog => dialog.getClientRects().length > 0), undefined, { timeout: 5000 })
const focusReturn = await page.evaluate(() => ({
  text: document.activeElement?.innerText?.trim(),
  className: document.activeElement?.className,
  aria: document.activeElement?.getAttribute("aria-label"),
  visible: getComputedStyle(document.activeElement).outlineStyle !== "none" || getComputedStyle(document.activeElement).boxShadow !== "none",
}))
await page.screenshot({ path: `${evidenceDir}/qa22-admin-catalog-detail-escape-2026-12-12.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, detailFailure, detail, validation, focusReturn }, null, 2))
