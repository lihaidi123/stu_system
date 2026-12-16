const task = await taskSpace("QA-22 forced-password long error layout")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const longError = "当前无法安全验证新密码策略，请保持网络连接并确认账户密码服务状态；本次修改未提交，当前密码与新密码输入已保留，您可以稍后重试，或联系学校信息中心并提供本页面显示的错误编号 QA-PASSWORD-POLICY-RETRY。"

await page.goto("http://127.0.0.1:5198/")
await page.cdp("Emulation.setDeviceMetricsOverride", { width: 1348, height: 663, deviceScaleFactor: 1, mobile: false })
await page.fetch("/api/v1/__qa/force-password-change", { method: "POST" })
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-TEACHER")
  localStorage.setItem("user", JSON.stringify({ id: 9902, username: "qa-teacher-trend", realName: "合成教师", role: "TEACHER", mustChangePassword: true }))
})
await page.reload()
await page.waitForSelector(".forced-password-form", { state: "visible", timeout: 10000 })
await page.fetch("/api/v1/__qa/long-password-error", { method: "POST" })
await page.fill('input[aria-label="当前临时密码"]', "Synthetic-Current-Only-123!")
await page.fill('input[aria-label="新密码"]', "Synthetic-New-Only-123!")
await page.fill('input[aria-label="再次输入新密码"]', "Synthetic-New-Only-123!")
await page.click("button.forced-password-submit")
await page.waitForSelector(".forced-password-error[role='alert']", { state: "visible", timeout: 5000 })
const layout = await page.evaluate(() => {
  const card = document.querySelector(".forced-password-card")
  const alert = document.querySelector(".forced-password-error")
  const submit = document.querySelector(".forced-password-submit")
  const rect = node => node?.getBoundingClientRect().toJSON()
  return {
    viewport: { width: innerWidth, height: innerHeight },
    rootWidth: document.documentElement.scrollWidth,
    card: rect(card), cardScrollWidth: card?.scrollWidth, cardClientWidth: card?.clientWidth,
    alert: rect(alert), alertText: alert?.innerText, alertHeight: alert?.scrollHeight, alertClientHeight: alert?.clientHeight,
    submit: rect(submit),
    fields: [...document.querySelectorAll(".forced-password-form input")].map(input => ({ type: input.type, value: input.value, rect: rect(input) })),
  }
})
if (layout.alertText !== longError || layout.rootWidth > layout.viewport.width + 1 || layout.cardScrollWidth > layout.cardClientWidth + 1 ||
    layout.alert.bottom > layout.submit.top || layout.alertHeight !== layout.alertClientHeight || layout.fields.some(field => field.rect.right > layout.card.right)) {
  throw new Error(`Forced-password long error overflow/overlap: ${JSON.stringify(layout)}`)
}

await page.focus('input[aria-label="再次输入新密码"]')
let saveFocused = false
for (let index = 0; index < 5; index += 1) {
  await page.keyboard.press("Tab")
  saveFocused = await page.evaluate(() => document.activeElement.closest(".forced-password-submit") === document.activeElement)
  if (saveFocused) break
}
const focus = await page.evaluate(() => ({
  text: document.activeElement?.innerText.trim(),
  focusVisible: document.activeElement?.matches(":focus-visible"),
  outline: getComputedStyle(document.activeElement).outline,
}))
if (!saveFocused || !focus.focusVisible || !focus.outline.includes("solid")) throw new Error(`Forced-password update action lost visible keyboard focus: ${JSON.stringify(focus)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-forced-password-long-error-focus-1348x663-2026-12-13.png` })
await page.fill('input[aria-label="当前临时密码"]', "")
await page.fill('input[aria-label="新密码"]', "")
await page.fill('input[aria-label="再次输入新密码"]', "")
console.log(JSON.stringify({ taskSpaceId: task.spaceId, layout, focus }, null, 2))
