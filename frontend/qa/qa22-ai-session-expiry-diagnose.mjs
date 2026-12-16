const found = (await listTaskSpaces()).find(space => space.name === "QA-22 AI session expiry roles" && space.ownership === "agent")
if (!found) throw new Error("Expected active TaskSpace is missing")
const task = await taskSpace(found.id)
const page = task.page("p1")
console.log(JSON.stringify({
  taskSpaceId: task.spaceId,
  tabs: await task.tabs(),
  state: await page.evaluate(() => ({
    url: location.href,
    role: JSON.parse(localStorage.getItem("user") || "null")?.role,
    nav: [...document.querySelectorAll(".new-nav-item")].map((node, index) => ({ index: index + 1, text: node.innerText.trim() })),
    body: document.body.innerText.slice(0, 900),
  })),
}, null, 2))
console.log((await page.snapshot()).slice(-2200))
