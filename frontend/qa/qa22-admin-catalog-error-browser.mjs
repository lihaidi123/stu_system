const spaceName = "QA-22 synthetic ADMIN catalog error state"
const existingSpace = (await listTaskSpaces()).find(space => space.name === spaceName && space.ownership === "agent")
const task = existingSpace ? await taskSpace(existingSpace.id) : await taskSpace(spaceName)
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"

await page.goto("http://127.0.0.1:5198")
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-ADMIN")
  localStorage.setItem("user", JSON.stringify({ id: 9901, username: "qa-admin-trend", realName: "合成管理员", role: "ADMIN" }))
  localStorage.setItem("ai-summary-enabled:9901", "false")
})
await page.reload()
await page.waitForSelector("loc=role:button[name='教学资料']", { state: "visible", timeout: 10000 })
await page.click("loc=role:button[name='教学资料']")
await page.waitForFunction(() => [...document.querySelectorAll(".foundation-directory .el-table__body tbody tr")].filter(row => row.innerText.trim()).length >= 4, undefined, { timeout: 10000 })
const populated = await page.evaluate(() => ({
  rows: [...document.querySelectorAll(".foundation-directory .el-table__body tbody tr")].filter(row => row.innerText.trim()).length,
  directories: document.querySelectorAll(".foundation-directory").length,
}))
if (populated.rows !== 4 || populated.directories !== 4) throw new Error("ADMIN catalog fixture did not return one row for each directory")
await page.screenshot({ path: `${evidenceDir}/qa22-admin-catalog-populated-2026-12-12.png` })

await page.fetch("/api/v1/__qa/catalog-delay", { method: "POST" })
await page.click("loc=role:button[name='筛选']")
await page.waitForSelector("css=.catalog-loading-state[role='status']", { state: "visible", timeout: 5000 })
const loadingState = await page.evaluate(() => ({
  status: document.querySelector(".catalog-loading-state")?.innerText,
  rows: [...document.querySelectorAll(".foundation-directory .el-table__body tbody tr")].filter(row => row.innerText.trim()).length,
  counts: [...document.querySelectorAll(".foundation-directory .panel-heading span")].map(node => node.innerText),
}))
if (!loadingState.status.includes("正在读取教学资料") || loadingState.rows !== 0 || loadingState.counts.some(count => count !== "数量未知")) throw new Error(`ADMIN catalog reload retained stale rows: ${JSON.stringify(loadingState)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-admin-catalog-loading-2026-12-12.png` })
await page.waitForFunction(() => [...document.querySelectorAll(".foundation-directory .el-table__body tbody tr")].filter(row => row.innerText.trim()).length === 4, undefined, { timeout: 10000 })

await page.fetch("/api/v1/__qa/catalog-failure", { method: "POST" })
await page.click("loc=role:button[name='筛选']")
await page.waitForSelector("css=.catalog-load-error[role='alert']", { state: "visible", timeout: 10000 })
const failureState = await page.evaluate(() => ({
  message: document.querySelector(".catalog-load-error[role='alert']")?.innerText,
  status: document.querySelector(".catalog-loading-state[role='status']")?.innerText,
  rowsByDirectory: [...document.querySelectorAll(".foundation-directory")].map(section => ({
    title: section.querySelector("h2")?.innerText,
    rows: [...section.querySelectorAll(".el-table__body tbody tr")].filter(row => row.innerText.trim()).map(row => row.innerText),
    count: section.querySelector(".panel-heading span")?.innerText,
  })),
  retryButtons: [...document.querySelectorAll(".catalog-load-error button")].filter(button => button.innerText.trim() === "重试").length,
  loading: Boolean(document.querySelector(".el-loading-mask")),
}))
await page.screenshot({ path: `${evidenceDir}/qa22-admin-catalog-failure-2026-12-12.png` })
const staleRows = failureState.rowsByDirectory.reduce((count, directory) => count + directory.rows.length, 0)
const knownCounts = failureState.rowsByDirectory.some(directory => directory.count !== "数量未知")
if (!failureState.message.includes("合成课程目录暂时无法读取") || failureState.retryButtons !== 1 || staleRows !== 0 || knownCounts) {
  throw new Error(`ADMIN catalog failure did not persist/recover safely: ${JSON.stringify(failureState)}`)
}
await page.focus("body")
await page.keyboard.press("Control+Home")
let retryFocused = false
for (let index = 0; index < 80; index += 1) {
  await page.keyboard.press("Tab")
  retryFocused = await page.evaluate(() => document.activeElement === document.querySelector(".catalog-load-error button"))
  if (retryFocused) break
}
if (!retryFocused) throw new Error("ADMIN catalog retry was not reachable by keyboard")
const focus = await page.evaluate(() => ({ outline: getComputedStyle(document.activeElement).outline, outlineOffset: getComputedStyle(document.activeElement).outlineOffset }))
if (!focus.outline.includes("solid 2px")) throw new Error(`ADMIN catalog retry focus is not visible: ${focus.outline}`)
await page.screenshot({ path: `${evidenceDir}/qa22-admin-catalog-retry-keyboard-2026-12-12.png` })
await page.keyboard.press("Enter")
await page.waitForFunction(() => [...document.querySelectorAll(".foundation-directory .el-table__body tbody tr")].filter(row => row.innerText.trim()).length === 4, undefined, { timeout: 10000 })
const recovered = await page.evaluate(() => ({
  error: Boolean(document.querySelector(".catalog-load-error[role='alert']")),
  rows: [...document.querySelectorAll(".foundation-directory .el-table__body tbody tr")].filter(row => row.innerText.trim()).length,
  counts: [...document.querySelectorAll(".foundation-directory .panel-heading span")].map(node => node.innerText),
}))
if (recovered.error || recovered.rows !== 4 || recovered.counts.some(count => count !== "1 项")) throw new Error(`ADMIN catalog retry did not recover all directories: ${JSON.stringify(recovered)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-admin-catalog-recovered-2026-12-12.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, populated, loadingState, failureState, focus, recovered }, null, 2))
