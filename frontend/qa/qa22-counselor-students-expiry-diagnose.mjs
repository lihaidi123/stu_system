const found = (await listTaskSpaces()).find(space => space.name === "QA-22 COUNSELOR student-list session expiry" && space.ownership === "agent")
if (!found) throw new Error("Expected task-owned TaskSpace is missing")
const task = await taskSpace(found.id)
const page = task.page("p1")
console.log(JSON.stringify(await page.evaluate(() => ({
  url: location.href,
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  body: document.body.innerText.slice(0, 2200),
  rows: [...document.querySelectorAll("table tbody tr")].map(row => row.innerText),
  alerts: [...document.querySelectorAll('[role="alert"]')].map(node => node.innerText),
  menus: [...document.querySelectorAll(".new-nav-item")].map(node => node.innerText),
})), null, 2))
console.log((await page.snapshot()).slice(0, 2400))
