const found = (await listTaskSpaces()).find(space => space.name === "QA-22 four-role AI long-history layout" && space.ownership === "agent")
if (!found) throw new Error("Expected active AI long-text TaskSpace missing")
const task = await taskSpace(found.id)
const page = task.page("p1")
console.log(JSON.stringify({
  taskSpaceId: task.spaceId,
  state: await page.evaluate(() => ({
    body: document.body.innerText.slice(-1700),
    placeholder: document.querySelector(".assistant-chart-history-placeholder")?.innerText,
    alert: document.querySelector(".assistant-chart-history-placeholder [role=alert]")?.innerText,
    chart: Boolean(document.querySelector(".assistant-chart-card")),
    row: [...document.querySelectorAll(".assistant-session-row")].map(node => node.innerText),
  })),
}, null, 2))
console.log((await page.snapshot()).slice(-2300))
