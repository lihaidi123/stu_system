const task = await taskSpace(35)
const page = task.page("p1")
console.log(JSON.stringify(await page.evaluate(() => [...document.querySelectorAll(".el-overlay, .el-overlay-dialog, .el-dialog__wrapper, .el-dialog, .el-dialog__body, .student-admin-content")].filter(node=>node.getBoundingClientRect().width>0).map(node => ({
  cls: node.className,
  client: { w: node.clientWidth, h: node.clientHeight },
  scroll: { w: node.scrollWidth, h: node.scrollHeight },
  overflow: { x: getComputedStyle(node).overflowX, y: getComputedStyle(node).overflowY },
  rect: node.getBoundingClientRect().toJSON(),
}))), null, 2))
