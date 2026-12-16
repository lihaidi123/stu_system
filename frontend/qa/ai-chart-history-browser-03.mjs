const task = await taskSpace(3)
const page = task.page("p1")
const result = await page.evaluate(() => {
  const button = document.querySelector('.assistant-chart-card button[aria-label="刷新图表数据"]')
  const computed = button ? getComputedStyle(button) : null
  const matches = []
  for (const [index, sheet] of [...document.styleSheets].entries()) {
    try {
      for (const rule of sheet.cssRules) {
        if (!rule.selectorText?.includes('focus-visible')) continue
        let applies = false
        try { applies = button?.matches(rule.selectorText) || false } catch {}
        if (applies) matches.push({ index, selector: rule.selectorText, outline: rule.style.outline, important: rule.style.getPropertyPriority('outline') })
      }
    } catch {}
  }
  return { button: Boolean(button), focusMatches: matches, computed: computed && {
    outline: computed.outline, outlineOffset: computed.outlineOffset,
  }, active: document.activeElement?.getAttribute('aria-label'), focusVisible: button?.matches(':focus-visible'),
  parentClass: button?.parentElement?.className, stylesheets: [...document.styleSheets].map((sheet, index) => ({
    index, href: sheet.href || 'inline',
  })) }
})
console.log({ taskSpaceId: task.spaceId, result })
