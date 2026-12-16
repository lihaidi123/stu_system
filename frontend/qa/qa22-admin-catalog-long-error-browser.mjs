const task = await taskSpace("QA-22 ADMIN catalog long-error layout")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const longText = "合成课程目录暂时无法读取，请检查当前网络连接、课程筛选条件与学院范围；如果问题持续存在，请稍后重试或联系教学管理支持人员。".repeat(3)

await page.goto("http://127.0.0.1:5198/")
await page.cdp("Emulation.setDeviceMetricsOverride", { width: 1348, height: 663, deviceScaleFactor: 1, mobile: false })
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-ADMIN")
  localStorage.setItem("user", JSON.stringify({ id: 9901, username: "qa-admin-trend", realName: "合成管理员", role: "ADMIN", mustChangePassword: false }))
  localStorage.setItem("ai-summary-enabled:9901", "false")
})
await page.reload()
await page.waitForSelector("loc=role:button[name='教学资料']", { state: "visible", timeout: 10000 })
await page.click("loc=role:button[name='教学资料']")
await page.waitForFunction(() => document.querySelectorAll(".foundation-directory tbody tr").length === 4, undefined, { timeout: 10000 })
await page.fetch("/api/v1/__qa/catalog-long-failure", { method: "POST" })
await page.click("loc=role:button[name='筛选']")
await page.waitForFunction(text => document.querySelector(".catalog-load-error[role='alert']")?.innerText.includes(text), longText, { timeout: 10000 })
const layout = await page.evaluate(() => {
  const alert = document.querySelector(".catalog-load-error")
  const text = alert?.querySelector("span")
  const retry = [...(alert?.querySelectorAll("button") || [])].find(button => button.innerText.trim() === "重试")
  const rect = node => node?.getBoundingClientRect().toJSON()
  return {
    viewport: { width: innerWidth, height: innerHeight },
    rootWidth: document.documentElement.scrollWidth,
    alertText: text?.innerText,
    alert: rect(alert), textRect: rect(text), retry: rect(retry),
    alertHeight: alert?.scrollHeight,
    alertClientHeight: alert?.clientHeight,
    textScrollHeight: text?.scrollHeight,
    textClientHeight: text?.clientHeight,
    retryVisible: Boolean(retry && rect(retry).width && rect(retry).height),
  }
})
if (!layout.alertText.includes("联系教学管理支持人员") || layout.rootWidth > layout.viewport.width + 1 ||
    !layout.retryVisible || layout.textScrollHeight > layout.textClientHeight + 1) {
  throw new Error(`Long catalog error layout overflow/clipping: ${JSON.stringify(layout)}`)
}
await page.evaluate(() => document.querySelector(".catalog-load-error")?.scrollIntoView({ block: "center" }))
await page.screenshot({ path: `${evidenceDir}/qa22-admin-catalog-long-error-1348x663-2026-12-13.png` })

await page.focus("body")
await page.keyboard.press("Control+Home")
let retryFocused = false
for (let index = 0; index < 80; index += 1) {
  await page.keyboard.press("Tab")
  retryFocused = await page.evaluate(() => {
    const alert = document.querySelector(".catalog-load-error")
    return Boolean(alert && document.activeElement?.innerText.trim() === "重试" && alert.contains(document.activeElement))
  })
  if (retryFocused) break
}
const focus = await page.evaluate(() => ({
  text: document.activeElement?.innerText.trim(),
  focusVisible: document.activeElement?.matches(":focus-visible"),
  outline: getComputedStyle(document.activeElement).outline,
  outlineOffset: getComputedStyle(document.activeElement).outlineOffset,
}))
if (!retryFocused || !focus.focusVisible || !focus.outline.includes("solid 2px")) throw new Error(`Retry focus missing on long alert: ${JSON.stringify(focus)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-admin-catalog-long-error-retry-focus-2026-12-13.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, layout, focus }, null, 2))
