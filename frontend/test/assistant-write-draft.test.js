import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const source = await readFile(new URL('../src/AssistantView.vue', import.meta.url), 'utf8')

test('assistant adds server preview cards from SSE and restores pending drafts from the owned conversation', () => {
  assert.match(source, /event === 'write_draft_ready'/)
  assert.match(source, /restoredConversationMessages\(data\.data\)/)
  assert.match(source, /data\.writeDrafts \|\| \[\]/)
  assert.match(source, /role: 'DRAFT'/)
})

test('chart pending SSE state is visible and cleared when chart becomes ready or the stream ends', () => {
  assert.match(source, /event === 'chart_pending'[\s\S]*?assistant\.chartPending = true/)
  assert.match(source, /event === 'chart_ready'[\s\S]*?assistant\.chartPending = false/)
  assert.match(source, /event === 'message_end'[\s\S]*?assistant\.chartPending = false/)
  assert.match(source, /message\.chartPending[\s\S]*?正在准备图表/)
})

test('interrupted assistant streams offer a read-only session status check and restore server state', () => {
  const readEvents = source.slice(source.indexOf('async function readEvents'), source.indexOf('\nfunction openWriteConfirmation'))
  assert.match(readEvents, /catch \(error\)/)
  assert.match(readEvents, /assistant\.text = ''/)
  assert.match(readEvents, /assistant\.chartPending = false/)
  assert.match(source, /recoveryAvailable = true/)
  assert.match(source, /async function refreshConversationStatus\(message\)/)
  assert.match(source, /api\.get\(`\/ai\/assistant\/conversations\/\$\{conversationId\}`\)/)
  assert.match(source, /role: 'REQUEST_STATUS'/)
  assert.match(source, /message\.role === 'REQUEST_STATUS'[\s\S]*?requestStatusLabel\(message\.status\)/)
  assert.match(source, /message\.recoveryAvailable[\s\S]*?检查会话状态/)
  assert.doesNotMatch(source, /refreshConversationStatus[\s\S]{0,500}api\.post\([^\n]*\/stream/)
})

test('password confirmation is sent only to the confirmation endpoint and execution token stays out of storage', () => {
  assert.match(source, /\/ai\/assistant\/write-drafts\/\$\{[^}]+\}\/confirmations/)
  assert.match(source, /\/ai\/assistant\/write-drafts\/\$\{[^}]+\}\/execute/)
  assert.match(source, /confirmationToken/)
  assert.doesNotMatch(source, /localStorage\.setItem\([^\n]*confirmationToken/)
})

test('grade draft preview and password dialog expose named, keyboard-usable controls', () => {
  assert.match(source, /assistant-write-draft-card/)
  assert.match(source, /<el-dialog[\s\S]*?确认/)
  assert.match(source, /draftOperationTitle\(writeConfirmDraft\?\.operation\)/)
  assert.match(source, /aria-label="当前账户密码"/)
  assert.match(source, /AI_WRITE_DRAFT_STALE/)
})

test('closing the confirmation dialog clears both visibility and draft state', () => {
  assert.match(source, /const writeConfirmDialogVisible = ref\(false\)/)
  assert.match(source, /function openWriteConfirmation\(message\) \{\s*writeConfirmDraft\.value = message\.draft\s*writeConfirmDialogVisible\.value = true/)
  assert.match(source, /function closeWriteConfirmation\(done\) \{\s*if \(writeConfirmBusy\.value\) return\s*writeConfirmDialogVisible\.value = false\s*writeConfirmDraft\.value = null/)
})

test('administrator drafts require scoped details to be saved before confirmation is enabled', () => {
  assert.match(source, /write-drafts\/\$\{message\.id\}\/details/)
  assert.match(source, /requiresInput/)
  assert.match(source, /保存补充信息/)
  assert.match(source, /requiresInput\?\.length/)
  assert.match(source, /studentNo: '学号'/)
  assert.match(source, /businessNo: '工号'/)
  assert.match(source, /username: '登录用户名'/)
})

test('supplement forms are only shown for still-active drafts', () => {
  assert.match(source, /message\.draft\.requiresInput\?\.length\s*&&\s*\['PREPARED', 'CONFIRMED'\]\.includes\(message\.status\)/)
})

test('active drafts can be cancelled through the cancel endpoint and update their state', () => {
  assert.match(source, /async function cancelDraft\(message\)/)
  assert.match(source, /api\.post\(`\/ai\/assistant\/write-drafts\/\$\{draftId\}\/cancel`\)/)
  assert.match(source, /message\.status = data\.data\.state \|\| 'CANCELLED'/)
  assert.match(source, /state === 'CANCELLED' \? '已取消'/)
  assert.match(source, /草稿已取消，不会执行。/)
  assert.match(source, /<el-button v-if="\['PREPARED', 'CONFIRMED'\]\.includes\(message\.status\)" text type="danger"/)
})

test('cancelled drafts hide supplement inputs and group the draft actions', async () => {
  const css = await readFile(new URL('../src/role-workspace.css', import.meta.url), 'utf8')
  assert.match(source, /assistant-write-draft-actions/)
  assert.match(css, /\.assistant-write-draft-actions\s*\{[^}]*display:\s*flex[^}]*flex-wrap:\s*wrap/s)
})

test('temporary staff-account password is collected only in the final confirmation dialog', () => {
  assert.match(source, /writeConfirmTemporaryPassword/)
  assert.match(source, /selected\.operation === 'ACCOUNT_CREATE'/)
  assert.match(source, /temporaryPassword/)
  assert.match(source, /autocomplete="new-password"/)
  assert.doesNotMatch(source, /localStorage\.setItem\([^\n]*temporaryPassword/)
})

test('assistant renders distinct student, account, and authorization draft labels and differences', () => {
  for (const operation of ['STUDENT_CREATE', 'STUDENT_UPDATE', 'STUDENT_DELETE', 'ACCOUNT_CREATE',
    'ACCOUNT_UPDATE', 'ACCOUNT_DELETE', 'COURSE_SCOPE_REPLACE', 'CLASS_SCOPE_REPLACE']) {
    assert.ok(source.includes(operation), `missing UI branch for ${operation}`)
  }
  assert.match(source, /授权集合/)
  assert.match(source, /学生人数统计/)
})

test('student deletion drafts disclose the included account unbind before confirmation', () => {
  assert.match(source, /accountBound: '账户绑定'/)
  assert.match(source, /value \? '已绑定' : '未绑定'/)
  assert.match(source, /message\.draft\.operation === 'STUDENT_DELETE' && message\.draft\.unbindAccount/)
  assert.match(source, /将同时解除该学生档案的学生账户绑定；账户保留，并撤销该账户现有登录/)
  assert.match(source, /operation === 'STUDENT_DELETE'\) return '核对学生档案字段。删除时会同时解除/)
})

test('account deletion confirmation identifies the target and shows the grants that will be removed', () => {
  assert.match(source, /function confirmationTarget\(draft\)[\s\S]*?Object\.keys\(after\)\.length[\s\S]*?draft\?\.targetBefore/)
  assert.match(source, /confirmationTarget\(writeConfirmDraft\)/)
  assert.match(source, /将移除的班级授权/)
  assert.match(source, /将移除的课程授权/)
  assert.match(source, /writeConfirmDraft\.before\?\.businessNo/)
  assert.match(source, /draft\?\.targetBefore\s*\|\|\s*\{\}/)
})

test('confirmation dialog preserves both old and new values for replacement and update drafts', () => {
  assert.match(source, /field\.before !== null/)
  assert.ok(source.includes('{{ field.before }} → </template>{{ field.after }}'))
})

test('expired or stale execution closes confirmation, clears secrets, and marks the draft invalid', () => {
  assert.match(source, /state === 'INVALIDATED' \? '已失效'/)
  assert.match(source, /'AI_CONFIRMATION_CONSUMED'[\s\S]*?card\.status = 'INVALIDATED'[\s\S]*?writeConfirmDialogVisible\.value = false/)
  assert.match(source, /writeConfirmDialogVisible\.value = false\s*writeConfirmDraft\.value = null\s*writeConfirmPassword\.value = ''\s*writeConfirmTemporaryPassword\.value = ''/)
  assert.doesNotMatch(source, /\['AI_WRITE_DRAFT_STALE', 'AI_WRITE_DRAFT_UNAVAILABLE', 'AI_CONFIRMATION_CONSUMED', 'AI_CONFIRMATION_UNAVAILABLE'\]/)
})

test('uniform unavailable execute errors keep the draft available for a legitimate token retry', () => {
  assert.match(source, /if \(\['AI_WRITE_DRAFT_STALE', 'AI_CONFIRMATION_CONSUMED'\]\.includes\(error\.response\?\.data\?\.code\)\)/)
  assert.match(source, /writeConfirmError\.value = error\.response\?\.data\?\.message/)
  assert.doesNotMatch(source, /\['AI_WRITE_DRAFT_STALE', 'AI_WRITE_DRAFT_UNAVAILABLE'/)
})

test('uncertain write execution retries reuse the original in-memory confirmation and request id', () => {
  const execution = source.slice(source.indexOf('async function executeWriteConfirmation'), source.indexOf('\nfunction inlineParts'))
  assert.match(execution, /writeConfirmRetry\.value\?\.draftId === selected\?\.draftId/)
  assert.match(execution, /requestId: executionRequest\.requestId/)
  assert.match(execution, /confirmationToken: executionRequest\.confirmationToken/)
  assert.match(execution, /!error\.response \|\| error\.response\.status >= 500/)
  assert.match(execution, /writeConfirmRetry\.value = executionRequest/)
  assert.match(source, /使用原请求安全重试/)
  assert.match(source, /writeConfirmRetry\.value = null/)
  assert.doesNotMatch(source, /localStorage\.setItem\([^\n]*(?:confirmationToken|requestId)/)
  assert.doesNotMatch(source, /sessionStorage\.setItem\([^\n]*(?:confirmationToken|requestId)/)
})

test('uncertain write retry removes the password prompt and focuses the next required action', () => {
  const retryFocus = source.slice(source.indexOf('watch(writeConfirmRetry'), source.indexOf('\nfunction closeWriteConfirmation'))
  const passwordPrompt = source.match(/<template v-if="!writeConfirmRetry">([\s\S]*?)<\/template>/)?.[1] || ''
  assert.match(retryFocus, /writeConfirmTemporaryPasswordInput\.value\?\.focus\(\)/)
  assert.match(retryFocus, /writeConfirmActionButton\.value\?\.\$el\?\.focus\?\.\(\)/)
  assert.match(passwordPrompt, /当前账户密码/)
  assert.match(passwordPrompt, /writeConfirmPasswordInput/)
  assert.match(source, /ref="writeConfirmActionButton"/)
  assert.match(source, /当前密码已清除。重试会复用原确认和请求标识/)
})

test('long draft controls stay within the scrollable message paint boundary', async () => {
  const css = await readFile(new URL('../src/role-workspace.css', import.meta.url), 'utf8')
  assert.match(css, /\.assistant-messages\s*\{[^}]*overflow:\s*auto[^}]*contain:\s*paint/s)
})
