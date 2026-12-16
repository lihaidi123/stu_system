const spaces = await listTaskSpaces()
const entry = spaces.find(item => item.name === "QA-22 TEACHER real API profile contact save")
if (!entry) throw new Error("Expected profile TaskSpace is missing")
const task = await taskSpace(entry.id)
const page = task.page("p1")
await page.cdp("Emulation.setDeviceMetricsOverride", { width: 1348, height: 663, deviceScaleFactor: 1, mobile: false })
await page.reload()
await page.waitForSelector("loc=role:button[name='teacher']", { state: "visible", timeout: 15000 })
await page.click("css=button.account-profile")
await page.waitForSelector(".profile-layout", { state: "visible", timeout: 15000 })
await page.waitForFunction(() => document.querySelector('input[aria-label="邮箱"]')?.value === "qa22.teacher.contact@example.org", undefined, { timeout: 15000 })
const persisted = await page.evaluate(() => ({
  heading: document.querySelector("h1")?.innerText,
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  phone: document.querySelector('input[aria-label="手机号"]')?.value,
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
}))
if (persisted.heading !== "个人中心" || persisted.email !== "qa22.teacher.contact@example.org" ||
    persisted.phone !== "13900139111" || persisted.role !== "TEACHER") {
  throw new Error(`Reloaded profile did not show persisted real API values: ${JSON.stringify(persisted)}`)
}
await page.screenshot({ path: "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state/qa22-teacher-profile-realapi-contact-persisted-2026-12-14.png" })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, persisted, viewport: await page.evaluate(() => ({ width: innerWidth, height: innerHeight })) }, null, 2))
