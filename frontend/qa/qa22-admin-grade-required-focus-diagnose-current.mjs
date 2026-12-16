const found = (await listTaskSpaces()).find(space => space.name === "QA-22 grade required-field focus" && space.ownership === "agent")
if (!found) throw new Error("Expected active grade validation TaskSpace is missing")
const task = await taskSpace(found.id)
const page = task.page("p1")
console.log(JSON.stringify(await page.evaluate(() => {
  const input = document.querySelector(".grade-form > label:nth-child(1) input")
  const select = document.querySelector(".grade-form > label:nth-child(1) .el-select")
  return {
    input: input?.outerHTML,
    select: select?.outerHTML,
    label: document.querySelector(".grade-form > label")?.outerHTML,
    errorId: document.querySelector("#grade-form-error")?.id,
    active: document.activeElement?.outerHTML,
  }
}), null, 2))
