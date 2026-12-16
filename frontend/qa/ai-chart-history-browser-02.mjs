const task = await taskSpace(3)
const page = task.page("p1")

await page.evaluate(() => document.activeElement?.blur())
let focus = null
for (let index = 0; index < 60; index++) {
  await page.keyboard.press("Tab")
  focus = await page.evaluate(() => {
    const element = document.activeElement
    const style = element ? getComputedStyle(element) : null
    return {
      label: element?.getAttribute("aria-label") || element?.innerText?.trim().slice(0, 50) || "",
      className: element?.className?.toString() || "",
      outline: style ? `${style.outlineWidth} ${style.outlineStyle} ${style.outlineColor}` : "",
    }
  })
  if (focus.label === "刷新图表数据") break
}
await page.screenshot({ path: "D:/ProjectsX/stu_system/docs/evidence/ai-chat/synthetic-student-chart-keyboard-focus-2026-12-11.png" })
console.log({ taskSpaceId: task.spaceId, focus, snapshot: await page.snapshot({ scope: "full_page" }) })
