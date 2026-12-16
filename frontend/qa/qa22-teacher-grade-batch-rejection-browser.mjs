const spaceName = "QA-22 TEACHER batch grade rejected row"
const existing = (await listTaskSpaces()).find(space => space.name === spaceName && space.ownership === "agent")
const task = existing ? await taskSpace(existing.id) : await taskSpace(spaceName)
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"

async function chooseRemoteStudent(row, query, optionName) {
  const input = `.batch-grade-row:nth-child(${row}) label:nth-child(1) input.el-select__input`
  await page.fill(input, query)
  await page.waitForSelector(`loc=role:option[name='${optionName}']`, { state: "visible", timeout: 5000 })
  await page.click(`loc=role:option[name='${optionName}']`)
}

async function chooseReadonlyOption(row, labelIndex, optionName) {
  const input = `.batch-grade-row:nth-child(${row}) label:nth-child(${labelIndex}) input.el-select__input`
  await page.focus(input)
  await page.keyboard.press("Enter")
  await page.waitForSelector(`loc=role:option[name='${optionName}']`, { state: "visible", timeout: 5000 })
  await page.click(`loc=role:option[name='${optionName}']`)
}

await page.goto("http://127.0.0.1:5198")
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-TEACHER")
  localStorage.setItem("user", JSON.stringify({ id: 9902, username: "qa-teacher-batch-reject", realName: "合成教师", role: "TEACHER" }))
  localStorage.setItem("ai-summary-enabled:9902", "false")
})
await page.reload()
await page.waitForSelector("loc=role:button[name='成绩录入']", { state: "visible", timeout: 10000 })
await page.click("loc=role:button[name='成绩录入']")
await page.waitForFunction(() => document.querySelectorAll(".grade-record-table tbody tr").length === 1, undefined, { timeout: 10000 })
await page.click("loc=role:button[name='批量录入']")
await page.waitForSelector(".grade-batch-dialog", { state: "visible", timeout: 5000 })

await chooseRemoteStudent(1, "SYN-TEACHER-01", "SYN-TEACHER-01 · 合成授权学生")
await chooseReadonlyOption(1, 2, "合成授权课程")
await chooseReadonlyOption(1, 3, "2025-2026 第二学期")
await page.fill("css=.batch-grade-row:nth-child(1) label:nth-child(5) input.el-input__inner", "")
await page.fill("css=.batch-grade-row:nth-child(1) label:nth-child(6) input.el-input__inner", "3")

await page.click("loc=role:button[name='添加一行']")
await page.waitForFunction(() => document.querySelectorAll(".batch-grade-row").length === 2, undefined, { timeout: 5000 })
await chooseRemoteStudent(2, "SYN-TEACHER-02", "SYN-TEACHER-02 · 合成授权学生乙")
await chooseReadonlyOption(2, 2, "合成授权课程")
await chooseReadonlyOption(2, 3, "2025-2026 第一学期")
await page.fill("css=.batch-grade-row:nth-child(2) label:nth-child(5) input.el-input__inner", "96")
await page.fill("css=.batch-grade-row:nth-child(2) label:nth-child(6) input.el-input__inner", "3")
await page.click("css=.grade-batch-dialog .el-dialog__header")
await page.waitForFunction(() => [...document.querySelectorAll(".el-select-dropdown")].every(node => node.getBoundingClientRect().width === 0), undefined, { timeout: 3000 })

const before = await page.evaluate(() => ({
  rows: [...document.querySelectorAll(".batch-grade-row")].map(row => ({
    text: row.innerText,
    inputs: [...row.querySelectorAll("input")].map(input => input.value),
  })),
  dialogVisible: [...document.querySelectorAll(".el-dialog.grade-batch-dialog")].some(node => node.getBoundingClientRect().width > 0),
  gradeRows: [...document.querySelectorAll(".grade-record-table tbody tr")].map(row => row.innerText),
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  viewport: { width: innerWidth, height: innerHeight },
}))

if (before.rows.length !== 2 || before.role !== "TEACHER" || !before.dialogVisible || before.gradeRows.length !== 1 ||
    !before.rows[0].text.includes("SYN-TEACHER-01") || !before.rows[0].text.includes("2025-2026 第二学期") || before.rows[0].inputs.at(-2) !== "" ||
    !before.rows[1].text.includes("SYN-TEACHER-02") || !before.rows[1].text.includes("2025-2026 第一学期") || before.rows[1].inputs.at(-2) !== "96.00") {
  throw new Error(`Expected one invalid and one complete synthetic row before submission: ${JSON.stringify(before)}`)
}

await page.screenshot({ path: `${evidenceDir}/qa22-teacher-grade-batch-invalid-row-2026-12-12.png` })
await page.click("loc=role:button[name='提交批次']")
await page.waitForSelector("text=合成批次需要至少一条完整成绩", { state: "visible", timeout: 10000 })

const rejected = await page.evaluate(() => ({
  message: [...document.querySelectorAll(".toast-card[role='alert']")].map(node => node.innerText).at(-1),
  dialogVisible: [...document.querySelectorAll(".el-dialog.grade-batch-dialog")].some(node => {
    const overlay = node.closest(".el-overlay")
    return node.getBoundingClientRect().width > 0 && getComputedStyle(overlay).display !== "none"
  }),
  rows: [...document.querySelectorAll(".batch-grade-row")].map(row => ({
    text: row.innerText,
    inputs: [...row.querySelectorAll("input")].map(input => input.value),
  })),
  gradeRows: [...document.querySelectorAll(".grade-record-table tbody tr")].map(row => row.innerText),
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  viewport: { width: innerWidth, height: innerHeight },
}))

if (!rejected.message.includes("合成批次需要至少一条完整成绩") || !rejected.dialogVisible || rejected.rows.length !== 2 ||
    rejected.rows[0].inputs.at(-2) !== "" || rejected.rows[1].inputs.at(-2) !== "96.00" ||
    rejected.gradeRows.length !== 1 || rejected.role !== "TEACHER") {
  throw new Error(`Batch rejection did not preserve draft and leave list unchanged: ${JSON.stringify(rejected)}`)
}

await page.screenshot({ path: `${evidenceDir}/qa22-teacher-grade-batch-rejected-preserved-2026-12-12.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, before, rejected }, null, 2))
