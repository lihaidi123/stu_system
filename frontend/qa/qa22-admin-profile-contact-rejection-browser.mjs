const spaceName = "QA-22 ADMIN profile contact rejection"
const existing = (await listTaskSpaces()).find(space => space.name===spaceName && space.ownership==="agent")
const task = existing ? await taskSpace(existing.id) : await taskSpace(spaceName)
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
await page.goto("http://127.0.0.1:5198")
await page.evaluate(()=>{
  localStorage.setItem("token","synthetic-ADMIN")
  localStorage.setItem("user",JSON.stringify({id:9901,username:"qa-admin-contact-reject",realName:"合成管理员",role:"ADMIN"}))
})
await page.reload()
await page.waitForSelector("loc=role:button[name='合成管理员']",{state:"visible",timeout:10000})
await page.click("css=button.account-profile")
await page.waitForSelector(".profile-layout",{state:"visible",timeout:10000})
await page.waitForFunction(()=>document.querySelector('input[aria-label="邮箱"]')?.value==="counselor@example.test" && document.querySelector('input[aria-label="手机号"]')?.value==="13800000003",undefined,{timeout:10000})
await page.fill('input[aria-label="邮箱"]',"synthetic-admin@invalid.test")
await page.fill('input[aria-label="手机号"]',"13900000001")
await page.click("loc=role:button[name='保存联系方式']")
await page.waitForSelector("css=.toast-card[role='alert']",{state:"visible",timeout:10000})
const rejected=await page.evaluate(()=>({
  message:document.querySelector(".toast-card[role='alert']")?.innerText,
  email:document.querySelector('input[aria-label="邮箱"]')?.value,
  phone:document.querySelector('input[aria-label="手机号"]')?.value,
  role:JSON.parse(localStorage.getItem("user")||"null")?.role,
  token:localStorage.getItem("token"),
  formVisible:Boolean(document.querySelector(".profile-layout")),
  viewport:{width:innerWidth,height:innerHeight},
  documentWidth:document.documentElement.scrollWidth,
}))
if(!rejected.message.includes("合成联系方式校验失败")||rejected.email!=="synthetic-admin@invalid.test"||rejected.phone!=="13900000001"||rejected.role!=="ADMIN"||rejected.token!=="synthetic-ADMIN"||!rejected.formVisible)throw new Error(`ADMIN contact rejection did not preserve entered state: ${JSON.stringify(rejected)}`)
await page.screenshot({path:`${evidenceDir}/qa22-admin-profile-contact-error-2026-12-12.png`})
console.log(JSON.stringify({taskSpaceId:task.spaceId,rejected},null,2))
