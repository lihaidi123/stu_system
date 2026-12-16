const task = await taskSpace(3)
const page = task.page("p1")
console.log({
  taskSpaceId: task.spaceId,
  url: await page.url(),
  snapshot: await page.snapshot({ scope: "full_page" }),
  apiSummary: await (await fetch("http://127.0.0.1:8188/qa/summary")).json(),
})
