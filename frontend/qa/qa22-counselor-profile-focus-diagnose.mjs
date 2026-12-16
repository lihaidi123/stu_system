const task = await taskSpace(14)
const page = task.page("p1")
const state = await page.evaluate(() => {
  const node = document.querySelector('input[aria-label="邮箱"]')
  node?.focus()
  const wrapper = node?.closest(".el-input__wrapper")
  const style = wrapper ? getComputedStyle(wrapper) : null
  const input = node?.closest(".el-input")
  const inputStyle = input ? getComputedStyle(input) : null
  return {
    focusVisible: node?.matches(":focus-visible"),
    wrapperClass: wrapper?.className,
    inputClass: input?.className,
    focusWithin: wrapper?.matches(":focus-within"),
    wrapperBorder: style?.border,
    borderColor: style?.borderColor,
    boxShadow: style?.boxShadow,
    focusBorderToken: style?.getPropertyValue("--el-input-focus-border-color"),
    inputBoxShadow: inputStyle?.boxShadow,
    outline: style?.outline,
  }
})
console.log(JSON.stringify({ taskSpaceId: task.spaceId, state }, null, 2))
