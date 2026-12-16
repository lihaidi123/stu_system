const spaceName = "QA-22 synthetic forced password change errors"
const existingSpace = (await listTaskSpaces()).find(space => space.name === spaceName && space.ownership === "agent")
const task = existingSpace ? await taskSpace(existingSpace.id) : await taskSpace(spaceName)
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"

await page.goto("http://127.0.0.1:5198")
await page.fetch("/api/v1/__qa/force-password-change", { method: "POST" })
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-TEACHER")
  localStorage.setItem("user", JSON.stringify({ id: 9902, username: "qa-teacher-trend", realName: "合成教师", role: "TEACHER", mustChangePassword: true }))
})
await page.reload()
await page.waitForSelector(".forced-password-form", { state: "visible", timeout: 10000 })
const initial = await page.snapshot()
if (!initial.includes("请先修改初始密码")) throw new Error("Forced password route did not replace the role workspace")
await page.screenshot({ path: `${evidenceDir}/qa22-forced-password-form-current-2026-12-12.png` })

await page.focus("body")
await page.keyboard.press("Control+Home")
const tabOrder = []
let reachedSubmit = false
for (let index = 0; index < 16; index += 1) {
  await page.keyboard.press("Tab")
  const item = await page.evaluate(() => ({
    label: document.activeElement.getAttribute("aria-label") || document.activeElement.innerText?.trim(),
    tag: document.activeElement.tagName,
    type: document.activeElement.getAttribute("type"),
    submit: document.activeElement.closest(".forced-password-submit") !== null,
  }))
  tabOrder.push(item)
  if (item.submit) {
    reachedSubmit = true
    break
  }
}
if (!reachedSubmit || tabOrder.filter(item => item.tag === "INPUT").map(item => item.label).slice(0, 3).join("|") !== "当前临时密码|新密码|再次输入新密码") throw new Error(`Unexpected forced-password keyboard order: ${JSON.stringify(tabOrder)}`)
const keyboard = await page.evaluate(() => ({
  label: document.activeElement.innerText.trim(),
  outline: getComputedStyle(document.activeElement).outline,
  outlineOffset: getComputedStyle(document.activeElement).outlineOffset,
}))
if (!keyboard.outline.includes("solid")) throw new Error(`Forced-password submit focus is not visible: ${keyboard.outline}`)
await page.screenshot({ path: `${evidenceDir}/qa22-forced-password-keyboard-submit-2026-12-12.png` })

await page.fill('.forced-password-form input[autocomplete="current-password"]', "wrong-current")
await page.fill('.forced-password-form input[autocomplete="new-password"] >> nth=0', "Synthetic-Aa1!")
await page.fill('.forced-password-form input[autocomplete="new-password"] >> nth=1', "Synthetic-Aa1?")
await page.press('.forced-password-form input[autocomplete="new-password"] >> nth=1', "Enter")
await page.waitForSelector(".forced-password-error[role='alert']", { state: "visible", timeout: 5000 })
const mismatch = await page.evaluate(() => ({
  message: document.querySelector(".forced-password-error")?.innerText,
  values: [...document.querySelectorAll(".forced-password-form input")].map(input => input.value),
}))
if (!mismatch.message.includes("两次输入的新密码不一致") || mismatch.values[1] !== "Synthetic-Aa1!" || mismatch.values[2] !== "Synthetic-Aa1?") throw new Error(`Password mismatch state did not preserve new-password inputs: ${JSON.stringify(mismatch)}`)
const afterMismatch = await page.fetch("/api/v1/__qa/password-change-stats")
if (JSON.parse(afterMismatch.body).requests !== 0) throw new Error("Client-side password mismatch unexpectedly reached the API")
await page.screenshot({ path: `${evidenceDir}/qa22-forced-password-confirmation-mismatch-2026-12-12.png` })

await page.fill('.forced-password-form input[autocomplete="current-password"]', "wrong-current")
await page.fill('.forced-password-form input[autocomplete="new-password"] >> nth=0', "Synthetic-Aa1!")
await page.fill('.forced-password-form input[autocomplete="new-password"] >> nth=1', "Synthetic-Aa1!")
await page.press('.forced-password-form input[autocomplete="new-password"] >> nth=1', "Enter")
await page.waitForSelector("text=当前密码不正确", { state: "visible", timeout: 10000 })
const serverRejection = await page.evaluate(() => ({
  message: document.querySelector(".forced-password-error")?.innerText,
  values: [...document.querySelectorAll(".forced-password-form input")].map(input => input.value),
  workspaceVisible: Boolean(document.querySelector(".new-nav")),
  token: localStorage.getItem("token"),
}))
const afterServerFailure = await page.fetch("/api/v1/__qa/password-change-stats")
if (!serverRejection.message.includes("当前密码不正确") || serverRejection.values[0] !== "wrong-current" || serverRejection.values[1] !== "Synthetic-Aa1!" || serverRejection.values[2] !== "Synthetic-Aa1!" || serverRejection.workspaceVisible || serverRejection.token !== "synthetic-TEACHER" || JSON.parse(afterServerFailure.body).requests !== 1) throw new Error(`Server password rejection state incorrect: ${JSON.stringify(serverRejection)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-forced-password-current-invalid-2026-12-12.png` })

console.log(JSON.stringify({ taskSpaceId: task.spaceId, tabOrder, keyboard, mismatch, serverRejection, requestCount: JSON.parse(afterServerFailure.body).requests }, null, 2))
