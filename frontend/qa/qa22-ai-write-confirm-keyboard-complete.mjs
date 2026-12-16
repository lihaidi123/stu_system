const task = await taskSpace("QA-22 ADMIN AI write confirmation keyboard")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"

await page.goto("http://127.0.0.1:5199/")
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-ai-write-review-token")
  localStorage.setItem("user", JSON.stringify({ id: 9001, username: "qa-admin", realName: "Synthetic Admin", role: "ADMIN", mustChangePassword: false }))
  localStorage.setItem("ai-summary-enabled:9001", "false")
})
await page.reload()
await page.waitForSelector("button.new-nav-item", { state: "visible", timeout: 10000 })
await page.click("button.new-nav-item:nth-child(6)")
await page.waitForSelector(".assistant-write-draft-card", { state: "visible", timeout: 10000 })
await page.waitForSelector(".assistant-write-draft-card button", { state: "visible", timeout: 5000 })
await page.click(".assistant-write-draft-card button", { label: "Open authorization confirmation" })
await page.waitForSelector(".assistant-write-confirm-dialog", { state: "visible", timeout: 10000 })
await page.waitForFunction(() => document.activeElement?.id === "ai-write-current-password", undefined, { timeout: 5000 })
const open = await page.evaluate(() => ({
  dialogTitle: document.querySelector(".assistant-write-confirm-dialog h2")?.innerText,
  activeId: document.activeElement?.id,
  activeLabel: document.activeElement?.getAttribute("aria-label"),
  outline: getComputedStyle(document.activeElement).boxShadow,
  summary: document.querySelector(".assistant-write-dialog-summary")?.innerText,
  viewport: { width: innerWidth, height: innerHeight },
}))
if (!open.dialogTitle?.includes("授权") || open.activeId !== "ai-write-current-password" || !open.summary.includes("Current Class") || !open.summary.includes("AI Test Class")) {
  throw new Error(`AI confirmation dialog initial state mismatch: ${JSON.stringify(open)}`)
}
await page.fill("#ai-write-current-password", "Synthetic-Current-Only-123!")
await page.screenshot({ path: `${evidenceDir}/qa22-admin-ai-write-confirm-password-focus-2026-12-13.png` })

const sequence = []
let sawCancel = false
let sawExecute = false
for (let index = 0; index < 16; index += 1) {
  await page.keyboard.press("Tab")
  const active = await page.evaluate(() => ({
    inside: Boolean(document.activeElement.closest(".assistant-write-confirm-dialog")),
    id: document.activeElement?.id,
    label: document.activeElement?.getAttribute("aria-label"),
    text: document.activeElement?.innerText?.trim(),
    focusVisible: document.activeElement?.matches(":focus-visible"),
    outline: getComputedStyle(document.activeElement).outline,
  }))
  sequence.push(active)
  if (!active.inside) throw new Error(`Tab escaped AI confirmation dialog: ${JSON.stringify({ index, active })}`)
  if (active.text === "取消") sawCancel = true
  if (active.text === "验证密码并执行") {
    sawExecute = true
    if (!active.focusVisible || !active.outline.includes("solid")) throw new Error(`Execute action focus not visible: ${JSON.stringify(active)}`)
    await page.screenshot({ path: `${evidenceDir}/qa22-admin-ai-write-confirm-execute-focus-2026-12-13.png` })
  }
}
if (!sawCancel || !sawExecute) throw new Error(`Dialog Tab sequence missed an action: ${JSON.stringify({ sawCancel, sawExecute, sequence })}`)

await page.keyboard.press("Escape")
await page.waitForSelector(".assistant-write-confirm-dialog", { state: "hidden", timeout: 5000 })
const returned = await page.evaluate(() => ({
  text: document.activeElement?.innerText.trim(),
  label: document.activeElement?.getAttribute("aria-label"),
  focusVisible: document.activeElement?.matches(":focus-visible"),
  outline: getComputedStyle(document.activeElement).outline,
  passwordCleared: !document.querySelector("#ai-write-current-password"),
}))
if (returned.text !== "检查并确认" || !returned.focusVisible || !returned.outline.includes("solid")) {
  throw new Error(`Escape did not return visible focus to invoking button: ${JSON.stringify(returned)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-admin-ai-write-confirm-escape-focus-return-2026-12-13.png` })
const mutations = (await page.events()).filter(event => event.method === "Network.requestWillBeSent" &&
  /write-drafts\/[^/]+\/(confirmations|execute)/.test(event.params?.request?.url || ""))
if (mutations.length) throw new Error(`Keyboard audit unexpectedly sent confirmation or execution requests: ${JSON.stringify(mutations)}`)
console.log(JSON.stringify({ taskSpaceId: task.spaceId, open, sequence, returned, mutations: mutations.length }, null, 2))
