const spaceName = "QA-22 TEACHER batch grade success"
const existing = (await listTaskSpaces()).find(space => space.name === spaceName && space.ownership === "agent")
if (!existing) throw new Error("Expected active QA-22 TaskSpace is missing")
const task = await taskSpace(existing.id)
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
async function chooseRemoteStudent(row, query, optionName) {
  const input = `.batch-grade-row:nth-child(${row}) label:nth-child(1) input.el-select__input`
  await page.fill(input, query)
  await page.waitForSelector(`loc=role:option[name='${optionName}']`, { state:"visible", timeout:5000 })
  await page.click(`loc=role:option[name='${optionName}']`)
}
async function chooseReadonlyOption(row, labelIndex, optionName) {
  const input = `.batch-grade-row:nth-child(${row}) label:nth-child(${labelIndex}) input.el-select__input`
  await page.focus(input)
  await page.keyboard.press("Enter")
  await page.waitForSelector(`loc=role:option[name='${optionName}']`, { state:"visible", timeout:5000 })
  await page.click(`loc=role:option[name='${optionName}']`)
}
await page.goto("http://127.0.0.1:5198")
await page.evaluate(()=>{
  localStorage.setItem("token","synthetic-TEACHER")
  localStorage.setItem("user",JSON.stringify({id:9902,username:"qa-teacher-batch",realName:"合成教师",role:"TEACHER"}))
  localStorage.setItem("ai-summary-enabled:9902","false")
})
await page.reload()
await page.waitForSelector("loc=role:button[name='成绩录入']",{state:"visible",timeout:10000})
await page.click("loc=role:button[name='成绩录入']")
await page.waitForFunction(()=>document.querySelectorAll(".grade-record-table tbody tr").length===1,undefined,{timeout:10000})
await page.click("loc=role:button[name='批量录入']")
await page.waitForSelector(".grade-batch-dialog",{state:"visible",timeout:5000})
await chooseRemoteStudent(1,"SYN-TEACHER-01","SYN-TEACHER-01 · 合成授权学生")
await chooseReadonlyOption(1,2,"合成授权课程")
await chooseReadonlyOption(1,3,"2025-2026 第二学期")
await page.fill("css=.batch-grade-row:nth-child(1) label:nth-child(5) input.el-input__inner","84")
await page.fill("css=.batch-grade-row:nth-child(1) label:nth-child(6) input.el-input__inner","3")
await page.click("loc=role:button[name='添加一行']")
await page.waitForFunction(()=>document.querySelectorAll(".batch-grade-row").length===2,undefined,{timeout:5000})
await chooseRemoteStudent(2,"SYN-TEACHER-02","SYN-TEACHER-02 · 合成授权学生乙")
await chooseReadonlyOption(2,2,"合成授权课程")
await chooseReadonlyOption(2,3,"2025-2026 第一学期")
await page.fill("css=.batch-grade-row:nth-child(2) label:nth-child(5) input.el-input__inner","96")
await page.fill("css=.batch-grade-row:nth-child(2) label:nth-child(6) input.el-input__inner","3")
await page.click("css=.grade-batch-dialog .el-dialog__header")
await page.waitForFunction(()=>[...document.querySelectorAll(".el-select-dropdown")].every(node=>node.getBoundingClientRect().width===0),undefined,{timeout:3000})
const before=await page.evaluate(()=>({
  rows:[...document.querySelectorAll(".batch-grade-row")].map(row=>({text:row.innerText,inputs:[...row.querySelectorAll("input")].map(input=>input.value)})),
  visible:[...document.querySelectorAll(".el-dialog.grade-batch-dialog")].some(node=>node.getBoundingClientRect().width>0),
  openDropdowns:[...document.querySelectorAll(".el-select-dropdown")].filter(node=>node.getBoundingClientRect().width>0).length,
  role:JSON.parse(localStorage.getItem("user")||"null")?.role,
}))
if(before.rows.length!==2||before.role!=="TEACHER"||!before.rows[0].text.includes("SYN-TEACHER-01")||!before.rows[0].text.includes("2025-2026 第二学期")||!before.rows[1].text.includes("SYN-TEACHER-02")||!before.rows[1].text.includes("2025-2026 第一学期")||!before.visible||before.openDropdowns!==0)throw new Error(`Batch form not fully populated: ${JSON.stringify(before)}`)
await page.screenshot({path:`${evidenceDir}/qa22-teacher-grade-batch-filled-2026-12-12.png`})
await page.click("loc=role:button[name='提交批次']")
await page.waitForSelector("text=成绩批次已保存",{state:"visible",timeout:10000})
await page.waitForFunction(()=>{
  const dialog=document.querySelector(".el-dialog.grade-batch-dialog")
  const overlay=dialog?.closest(".el-overlay")
  const dialogClosed=!dialog || getComputedStyle(overlay).display==="none" || dialog.getBoundingClientRect().width===0
  return document.querySelectorAll(".grade-record-table tbody tr").length===3 && dialogClosed
},undefined,{timeout:10000})
const success=await page.evaluate(()=>({
  message:[...document.querySelectorAll(".el-message")].map(node=>node.innerText).find(text=>text.includes("成绩批次已保存"))||"成绩批次已保存",
  rows:[...document.querySelectorAll(".grade-record-table tbody tr")].map(row=>row.innerText),
  dialogVisible:[...document.querySelectorAll(".el-dialog.grade-batch-dialog")].some(node=>node.getBoundingClientRect().width>0),
  viewport:{width:innerWidth,height:innerHeight},
  documentWidth:document.documentElement.scrollWidth,
}))
if(success.rows.length!==3||success.dialogVisible||!success.rows.some(row=>row.includes("SYN-TEACHER-01")&&row.includes("2025-2026 第二学期")&&row.includes("84.00"))||!success.rows.some(row=>row.includes("SYN-TEACHER-02")&&row.includes("2025-2026 第一学期")&&row.includes("96.00")))throw new Error(`Batch result refresh mismatch: ${JSON.stringify(success)}`)
await page.evaluate(()=>document.querySelector(".grade-record-table")?.scrollIntoView({block:"start"}))
await page.screenshot({path:`${evidenceDir}/qa22-teacher-grade-batch-success-rows-2026-12-12.png`})
console.log(JSON.stringify({taskSpaceId:task.spaceId,before,success},null,2))
