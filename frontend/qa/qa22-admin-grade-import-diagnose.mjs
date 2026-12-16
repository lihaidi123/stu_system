const found = (await listTaskSpaces()).find(space => space.name === "QA-22 ADMIN grade import UI" && space.ownership === "agent")
if (!found) throw new Error("Expected active grade-import TaskSpace is missing")
const task = await taskSpace(found.id)
const page = task.page("p1")
console.log(JSON.stringify({
  taskSpaceId: task.spaceId,
  state: await page.evaluate(() => ({
    url: location.href,
    user: localStorage.getItem("user"),
    tokenPresent: Boolean(localStorage.getItem("token")),
    body: document.body.innerText.slice(-1600),
    file: [...document.querySelectorAll("input[type=file]")].map(input => ({ value: input.value, files: [...input.files].map(file => file.name) })),
    report: document.querySelector(".import-result")?.innerText,
    toast: [...document.querySelectorAll(".el-message,.toast-card")].map(item => item.innerText),
  })),
}, null, 2))
console.log((await page.snapshot()).slice(-1800))
