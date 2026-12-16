const spaceName = "QA-22 ADMIN grade entry successful single create"
const existing = (await listTaskSpaces()).find(space => space.name === spaceName && space.ownership === "agent")
if (!existing) throw new Error("Expected task-owned QA-22 TaskSpace was not found")
const task = await taskSpace(existing.id)
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
await page.goto("http://127.0.0.1:5198")
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-ADMIN")
  localStorage.setItem("user", JSON.stringify({ id: 9901, username: "qa-admin-grade-success", realName: "合成管理员", role: "ADMIN" }))
  localStorage.setItem("ai-summary-enabled:9901", "false")
})
await page.reload()
await page.waitForSelector("loc=role:button[name='成绩管理']", { state:"visible", timeout:10000 })
await page.click("loc=role:button[name='成绩管理']")
await page.waitForFunction(() => document.querySelectorAll(".grade-record-table tbody tr").length === 1, undefined, { timeout:10000 })
await page.fetch("/api/v1/__qa/grade-write-scenario", { method:"POST", headers:{"content-type":"application/json"}, body:JSON.stringify({scenario:"success"}) })
await page.fill("css=.grade-form input.el-select__input >> nth=0", "SYN-TEACHER-01")
await page.waitForSelector("loc=role:option[name='SYN-TEACHER-01 · 合成授权学生']", { state:"visible", timeout:5000 })
await page.click("loc=role:option[name='SYN-TEACHER-01 · 合成授权学生']")
await page.click("css=.grade-form .el-select >> nth=1")
await page.click("loc=role:option[name='目录合成课程']")
await page.click("css=.grade-form .el-select >> nth=2")
await page.click("loc=role:option[name='2025-2026 第二学期']")
await page.fill("css=.grade-form input.el-input__inner >> nth=0", "91")
await page.fill("css=.grade-form input.el-input__inner >> nth=1", "3")
const before = await page.evaluate(() => ({
  fields:[...document.querySelectorAll(".grade-form input")].map(input=>input.value),
  selections:[...document.querySelectorAll(".grade-form .el-select")].map(node=>node.innerText.trim()),
  rowCount:document.querySelectorAll(".grade-record-table tbody tr").length,
}))
if (!before.selections.some(text=>text.includes("SYN-TEACHER-01")) || !before.selections.some(text=>text.includes("目录合成课程")) || !before.selections.some(text=>text.includes("2025-2026 第二学期")) || Number(before.fields.at(-2))!==91 || Number(before.fields.at(-1))!==3) throw new Error(`Synthetic grade form incomplete: ${JSON.stringify(before)}`)
await page.click("loc=role:button[name='保存成绩']")
await page.waitForSelector("text=成绩已保存", { state:"visible", timeout:10000 })
await page.waitForFunction(() => {
  const rows=[...document.querySelectorAll(".grade-record-table tbody tr")]
  return rows.length===2 && rows.some(row=>row.innerText.includes("2025-2026 第二学期") && row.innerText.includes("91.00"))
},undefined,{timeout:10000})
const success=await page.evaluate(()=>({
  message:[...document.querySelectorAll(".el-message")].map(node=>node.innerText).find(text=>text.includes("成绩已保存")) || "成绩已保存",
  rows:[...document.querySelectorAll(".grade-record-table tbody tr")].map(row=>row.innerText),
  fields:[...document.querySelectorAll(".grade-form input")].map(input=>input.value),
  role:JSON.parse(localStorage.getItem("user")||"null")?.role,
  viewport:{width:innerWidth,height:innerHeight},
  documentWidth:document.documentElement.scrollWidth,
}))
if(success.role!=="ADMIN" || success.rows.length!==2 || !success.fields.every(value=>value==="")) throw new Error(`ADMIN grade success state mismatch: ${JSON.stringify(success)}`)
await page.evaluate(()=>document.querySelector("#grade-entry")?.scrollIntoView({block:"start"}))
await page.screenshot({path:`${evidenceDir}/qa22-admin-grade-write-success-form-2026-12-12.png`})
await page.evaluate(()=>document.querySelector(".grade-record-table")?.scrollIntoView({block:"start"}))
await page.screenshot({path:`${evidenceDir}/qa22-admin-grade-write-success-rows-2026-12-12.png`})
console.log(JSON.stringify({taskSpaceId:task.spaceId,before,success},null,2))
