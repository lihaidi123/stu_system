const task = await taskSpace(3)
const page = task.page("p1")
const viewport = await page.evaluate(() => ({
  width: window.innerWidth,
  height: window.innerHeight,
  documentWidth: document.documentElement.scrollWidth,
  documentHeight: document.documentElement.scrollHeight,
}))
console.log({ taskSpaceId: task.spaceId, viewport })
