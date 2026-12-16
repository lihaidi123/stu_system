const task = await taskSpace(27)
const page = task.page('p2')
const roles = [
  { role: 'ADMIN', menu: 6, permissionScope: '管理员当前管理范围', chartScope: '管理员可见范围' },
  { role: 'TEACHER', menu: 4, permissionScope: '教师仅限授权班级与课程的交集', chartScope: '授权班级与课程交集' },
  { role: 'COUNSELOR', menu: 4, permissionScope: '辅导员仅限负责班级', chartScope: '负责班级' },
  { role: 'STUDENT', menu: 3, permissionScope: '学生仅查询本人', chartScope: '本人' },
]
const base = 'http://127.0.0.1:5213/'
for (const item of roles) {
  await page.goto(base)
  await page.evaluate(role => {
    const id = `synthetic-${role.toLowerCase()}`
    localStorage.setItem('token', `synthetic-${role}`)
    localStorage.setItem('user', JSON.stringify({ id, username:id, realName:`Synthetic ${role}`, role, mustChangePassword:false }))
    localStorage.setItem(`ai-summary-enabled:${id}`, 'false')
  }, item.role)
  await page.reload({ waitUntil:'domcontentloaded' })
  await page.cdp('Emulation.setDeviceMetricsOverride',{width:1440,height:900,deviceScaleFactor:1,mobile:false})
  await page.waitForTimeout(300)
  await page.click(`button.new-nav-item:nth-child(${item.menu})`)
  await page.waitForSelector('.assistant-chart-history-placeholder button',{timeout:8000})
  const baseState=await page.evaluate(()=>({
    role:JSON.parse(localStorage.getItem('user')||'{}').role,
    scope:document.querySelector('.assistant-permission')?.innerText||'',
    placeholder:document.querySelector('.assistant-chart-history-placeholder')?.innerText||'',
  }))
  if (baseState.role!==item.role || !baseState.scope.includes(item.permissionScope)) throw new Error(`role/scope mismatch: ${JSON.stringify(baseState)}`)
  await page.screenshot({path:`D:/ProjectsX/stu_system/docs/evidence/ai-chat/stage2-${item.role.toLowerCase()}-chart-history-2026-12-13.png`})

  await page.click('.assistant-chart-history-placeholder button')
  await page.waitForSelector('.assistant-chart-history-placeholder [role="alert"]',{timeout:5000})
  const failed=await page.evaluate(()=>({
    text:document.querySelector('.assistant-chart-history-placeholder')?.innerText||'',
    retry:Boolean(document.querySelector('.assistant-chart-history-placeholder button')),
    cards:document.querySelectorAll('.assistant-chart-card').length,
  }))
  if (!failed.text.includes('Synthetic 图表服务暂时不可用') || !failed.retry || failed.cards!==0) throw new Error(`chart failure state invalid for ${item.role}: ${JSON.stringify(failed)}`)
  await page.screenshot({path:`D:/ProjectsX/stu_system/docs/evidence/ai-chat/stage2-${item.role.toLowerCase()}-chart-failure-2026-12-13.png`})

  await page.click('.assistant-chart-history-placeholder button')
  await page.waitForSelector('.assistant-chart-card',{timeout:8000})
  await page.waitForSelector('.assistant-chart-card table tbody tr',{timeout:5000})
  await page.evaluate(()=>document.activeElement?.blur())
  let keyboardFocus=null
  for (let index=0; index<60; index++) {
    await page.keyboard.press('Tab')
    keyboardFocus=await page.evaluate(()=>{
      const element=document.activeElement, style=element?getComputedStyle(element):null
      return {label:element?.getAttribute('aria-label')||'',focusVisible:element?.matches(':focus-visible')||false,
        outline:style?`${style.outlineWidth} ${style.outlineStyle} ${style.outlineColor}`:'',offset:style?.outlineOffset||''}
    })
    if (keyboardFocus.label==='刷新图表数据') break
  }
  if (!keyboardFocus || keyboardFocus.label!=='刷新图表数据' || !keyboardFocus.focusVisible || !keyboardFocus.outline.includes('2px solid')) {
    throw new Error(`chart keyboard focus failed for ${item.role}: ${JSON.stringify(keyboardFocus)}`)
  }
  const recovered=await page.evaluate(()=>({
    title:document.querySelector('.assistant-chart-card h3')?.innerText||'',
    scope:document.querySelector('.assistant-chart-heading')?.innerText||'',
    canvas:Boolean(document.querySelector('.assistant-chart-canvas[role="img"]')),
    rows:document.querySelectorAll('.assistant-chart-table tbody tr').length,
    documentWidth:document.documentElement.scrollWidth,
    viewportWidth:innerWidth,
  }))
  if (!recovered.canvas || recovered.rows!==2 || recovered.documentWidth!==recovered.viewportWidth || !recovered.scope.includes(item.chartScope)) {
    throw new Error(`chart recovery result invalid for ${item.role}: ${JSON.stringify(recovered)}`)
  }
  await page.screenshot({path:`D:/ProjectsX/stu_system/docs/evidence/ai-chat/stage2-${item.role.toLowerCase()}-chart-recovered-2026-12-13.png`})
  console.log({role:item.role,baseState,failed,keyboardFocus,recovered})
}
const apiSummary=await (await fetch('http://127.0.0.1:8188/qa/summary')).json()
console.log({taskSpaceId:task.spaceId,apiSummary})
