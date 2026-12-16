const task = await taskSpace("QA-22 forced password change delayed submit")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
await page.goto("http://127.0.0.1:5198")
await page.fetch("/api/v1/__qa/force-password-change", { method:"POST" })
await page.evaluate(()=>{
  localStorage.setItem("token","synthetic-TEACHER")
  localStorage.setItem("user",JSON.stringify({id:9902,username:"qa-teacher-password-delay",realName:"合成教师",role:"TEACHER",mustChangePassword:true}))
})
await page.reload()
await page.waitForSelector(".forced-password-form",{state:"visible",timeout:10000})
await page.fetch("/api/v1/__qa/password-change-delay",{method:"POST",headers:{"content-type":"application/json"},body:JSON.stringify({delayMs:1300})})
await page.fill('input[aria-label="当前临时密码"]',"synthetic-current-password")
await page.fill('input[aria-label="新密码"]',"Delay-Teacher-2026!")
await page.fill('input[aria-label="再次输入新密码"]',"Delay-Teacher-2026!")
await page.press('input[aria-label="再次输入新密码"]',"Enter")
await page.waitForFunction(()=>document.querySelector(".forced-password-submit")?.disabled===true,undefined,{timeout:5000})
await new Promise(resolve=>setTimeout(resolve,120))
const during = await page.evaluate(()=>({
  updateDisabled:document.querySelector(".forced-password-submit")?.disabled===true,
  updateLoading:document.querySelector(".forced-password-submit")?.classList.contains("is-loading")===true,
  logoutDisabled:document.querySelector(".forced-password-logout")?.disabled===true,
  formVisible:Boolean(document.querySelector(".forced-password-form")),
  passwordInputsMasked:[...document.querySelectorAll(".forced-password-form input")].every(input=>input.type==="password"),
  allInputsRetained:[...document.querySelectorAll(".forced-password-form input")].every(input=>input.value.length>0),
  workspaceVisible:Boolean(document.querySelector(".new-nav")),
  alert:document.querySelector(".forced-password-error[role='alert']")?.innerText||"",
  viewport:{width:innerWidth,height:innerHeight},
}))
const requestCountBeforeSecondEnter=JSON.parse((await page.fetch("/api/v1/__qa/password-change-stats")).body).requests
await page.press('input[aria-label="再次输入新密码"]',"Enter")
await new Promise(resolve=>setTimeout(resolve,120))
const requestCountAfterSecondEnter=JSON.parse((await page.fetch("/api/v1/__qa/password-change-stats")).body).requests
if(!during.updateDisabled||!during.logoutDisabled||!during.formVisible||!during.passwordInputsMasked||!during.allInputsRetained||during.workspaceVisible||during.alert||requestCountBeforeSecondEnter!==1||requestCountAfterSecondEnter!==1)throw new Error(`Forced password saving state mismatch: ${JSON.stringify({during,requestCountBeforeSecondEnter,requestCountAfterSecondEnter})}`)
await page.screenshot({path:`${evidenceDir}/qa22-forced-password-change-loading-2026-12-12.png`})
await page.waitForSelector("text=初始密码已更新，请使用新密码重新登录",{state:"visible",timeout:10000})
const completed=await page.evaluate(()=>({
 token:localStorage.getItem("token"),user:localStorage.getItem("user"),
 loginVisible:Boolean(document.querySelector('input[aria-label="用户名或学号 / 工号"]')),
 passwordEmpty:document.querySelector('input[aria-label="密码"]')?.value==="",
 answerEmpty:document.querySelector('input[aria-label="验证码"]')?.value==="",
 challengeLoaded:document.querySelector('img[alt="登录验证码图片"]')?.naturalWidth>0,
 message:document.querySelector('[role="alert"]')?.innerText,
}))
if(completed.token||completed.user||!completed.loginVisible||!completed.passwordEmpty||!completed.answerEmpty||!completed.challengeLoaded||completed.message!=="初始密码已更新，请使用新密码重新登录")throw new Error(`Delayed password completion recovery mismatch: ${JSON.stringify(completed)}`)
await page.evaluate(()=>{const image=document.querySelector('img[alt="登录验证码图片"]');if(image)image.style.filter="blur(8px)"})
await page.screenshot({path:`${evidenceDir}/qa22-forced-password-change-delay-complete-2026-12-12.png`})
console.log(JSON.stringify({taskSpaceId:task.spaceId,during,requestCountBeforeSecondEnter,requestCountAfterSecondEnter,completed},null,2))
