<script setup>
import { computed, defineAsyncComponent, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import axios from 'axios'
import { recoverStreamReadFailure } from './assistant-stream-recovery.js'
import { ElButton, ElDialog, ElEmpty, ElInput, ElMessage, ElSwitch } from 'element-plus'
import { Delete, EditPen, Expand, Fold, Promotion, Refresh, Close } from '@element-plus/icons-vue'

const AssistantChart = defineAsyncComponent(() => import('./AssistantChart.vue'))
const emit = defineEmits(['logout'])

const api = axios.create({ baseURL: '/api/v1' })
api.interceptors.request.use(config => {
  const token = localStorage.getItem('token')
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

const sessions = ref([])
const selectedId = ref('')
const draft = ref('')
const busy = ref(false)
const chartEnabled = ref(false)
const sessionsVisible = ref(true)
const historyBusy = ref(false)
const sessionsLoadError = ref('')
const messages = ref([])
const messagesElement = ref(null)
const currentRequestId = ref('')
const streamController = ref(null)
const refreshingChart = ref(false)
const writeConfirmDraft = ref(null)
const writeConfirmDialogVisible = ref(false)
const writeConfirmPasswordInput = ref(null)
const writeConfirmActionButton = ref(null)
const writeConfirmTemporaryPasswordInput = ref(null)
const writeConfirmPassword = ref('')
const writeConfirmTemporaryPassword = ref('')
const writeConfirmError = ref('')
const writeConfirmBusy = ref(false)
const writeConfirmRetry = ref(null)
const draftInputs = ref({})
const draftInputErrors = ref({})
let chartRefreshSequence = 0
let sessionLoadSequence = 0
const threadTitle = computed(() => {
  if (!messages.value.length) return '小助手'
  const current = sessions.value.find(item => item.conversationId === selectedId.value)
  return current?.title && current.title !== '新会话' ? current.title : '小助手'
})
const canSend = computed(() => Boolean(draft.value.trim()) && !busy.value)
watch(messages, () => {
  nextTick(() => {
    const element = messagesElement.value
    if (element) element.scrollTop = element.scrollHeight
  })
}, { deep: true })

async function loadSessions(preferredId = '') {
  historyBusy.value = true
  sessionsLoadError.value = ''
  try {
    const { data } = await api.get('/ai/assistant/conversations')
    sessions.value = data.data.items
    const nextId = preferredId || (sessions.value.some(item => item.conversationId === selectedId.value) ? selectedId.value : '')
    if (nextId) {
      selectedId.value = nextId
    }
    else if (sessions.value.length) await selectSession(sessions.value[0].conversationId)
    else { selectedId.value = ''; messages.value = [] }
  } catch (error) {
    if (error.response?.status === 401) {
      const currentUser = JSON.parse(localStorage.getItem('user') || 'null')
      emit('logout', currentUser?.username || '', '登录已过期，请重新登录')
      return
    }
    sessionsLoadError.value = error.response?.data?.message || '会话列表暂时无法读取，请重试。'
  } finally { historyBusy.value = false }
}

function restoredConversationMessages(data) {
  const restored = (data.messages || []).flatMap(item => {
    const entries = [{ id: item.messageId, role: item.role, text: item.text, status: item.status }]
    const hasAnswer = Boolean(item.responseText)
    if (hasAnswer) entries.push({
      id: `${item.messageId}-answer`, role: 'ASSISTANT', text: item.responseText, status: item.status, historical: true,
    })
    if (item.role === 'USER') {
      const pending = ['QUEUED', 'RUNNING'].includes(item.status)
      if (pending || ['FAILED', 'CANCELLED'].includes(item.status)) entries.push({
        id: `${item.messageId}-status`, role: 'REQUEST_STATUS', status: item.status, recoveryAvailable: pending,
      })
    }
    if (item.chartBlocks?.length) {
      if (!hasAnswer) entries.push({ id: `${item.messageId}-answer`, role: 'ASSISTANT',
        text: item.responseHidden
          ? '历史回答关联权限范围数据，当前权限或数据范围已变化，未直接回放。请重新查询图表获取当前数据。'
          : '历史回答不可用。重新查询图表以获取当前数据。', status: 'COMPLETED' })
      for (const block of item.chartBlocks) entries.push({ id: block.blockId, role: 'CHART',
        chartBlockId: block.blockId, chart: null, status: 'COMPLETED' })
    } else if (!hasAnswer && item.status === 'COMPLETED') {
      entries.push({ id: `${item.messageId}-answer`, role: 'ASSISTANT',
        text: item.responseHidden
          ? '此历史回答关联权限范围数据，当前权限或数据范围已变化，未直接回放。请重新提问获取最新结果。'
          : '此历史回答不可用，请重新提问以获取当前信息。', status: 'COMPLETED' })
    } else if (item.role === 'ASSISTANT' && !hasAnswer) {
      entries[0].text = '此历史回答不可用，请重新提问以获取当前信息。'
    }
    return entries
  })
  restored.push(...(data.writeDrafts || []).map(item => {
    initializeDraftInputs(item)
    return { id: item.draftId, role: 'DRAFT', draft: item, status: item.state }
  }))
  return restored
}

function requestStatusLabel(status) {
  return ({
    QUEUED: '请求尚未开始；稍后检查状态，避免重复提交。',
    RUNNING: '请求仍在处理中；稍后检查状态，避免重复提交。',
    COMPLETED: '请求已完成；可查看已保存的回答和下方变更草稿。',
    FAILED: '请求已失败。请检查下方草稿状态后，再决定是否重新提交。',
    CANCELLED: '请求已取消。',
  })[status] || '请求状态未知；请稍后重新检查。'
}

async function selectSession(id) {
  const loadSequence = ++sessionLoadSequence
  chartRefreshSequence++
  refreshingChart.value = false
  if (busy.value) stopStream()
  selectedId.value = id
  messages.value = []
  try {
    const { data } = await api.get(`/ai/assistant/conversations/${id}`)
    if (loadSequence !== sessionLoadSequence || selectedId.value !== id) return
    messages.value = restoredConversationMessages(data.data)
  } catch (error) {
    if (loadSequence === sessionLoadSequence && selectedId.value === id) {
      ElMessage.error(error.response?.data?.message || '会话暂时无法读取')
    }
  }
}

async function refreshConversationStatus(message) {
  const conversationId = selectedId.value
  if (!conversationId || message.recoveryBusy) return
  message.recoveryBusy = true
  message.recoveryError = ''
  try {
    const { data } = await api.get(`/ai/assistant/conversations/${conversationId}`)
    if (selectedId.value !== conversationId || !messages.value.includes(message)) return
    messages.value = restoredConversationMessages(data.data)
  } catch (error) {
    if (selectedId.value === conversationId && messages.value.includes(message)) {
      message.recoveryError = error.response?.data?.message || '会话状态暂时无法读取，请稍后重试。'
    }
  } finally {
    message.recoveryBusy = false
  }
}

async function createSession() {
  const loadSequence = ++sessionLoadSequence
  chartRefreshSequence++
  refreshingChart.value = false
  if (busy.value) stopStream()
  try {
    const { data } = await api.post('/ai/assistant/conversations')
    if (loadSequence !== sessionLoadSequence) return
    selectedId.value = data.data.conversationId
    messages.value = []
    await loadSessions(selectedId.value)
  } catch (error) {
    if (loadSequence === sessionLoadSequence) ElMessage.error(error.response?.data?.message || '无法新建会话')
  }
}

async function refreshChart(message) {
  const originalId = message.chartBlockId || message.chart?.chartId
  const conversationId = selectedId.value
  if (refreshingChart.value || !originalId) return
  const sequence = ++chartRefreshSequence
  refreshingChart.value = true
  message.chartError = ''
  try {
    const route = message.chartBlockId
      ? `/ai/assistant/conversations/${conversationId}/charts/${message.chartBlockId}`
      : `/ai/assistant/charts/${originalId}`
    const { data } = await api.get(route)
    if (sequence !== chartRefreshSequence || selectedId.value !== conversationId || !messages.value.includes(message)
      || (message.chartBlockId ? message.chartBlockId !== originalId : message.chart?.chartId !== originalId)) return
    message.chart = data.data
  } catch (error) {
    if (sequence === chartRefreshSequence && selectedId.value === conversationId && messages.value.includes(message)) {
      const status = error.response?.status
      message.chartError = status === 401
        ? '登录状态已失效，请重新登录后查看图表。'
        : status === 403
          ? '当前账户暂时无法读取此图表，请刷新会话后重试。'
          : status === 404 || status === 410
            ? '图表记录已失效，请重新提问生成图表。'
            : error.response?.data?.message || '图表数据暂时无法刷新，请稍后重试。'
    }
  } finally {
    if (sequence === chartRefreshSequence) refreshingChart.value = false
  }
}

async function removeSession(id) {
  try {
    await api.delete(`/ai/assistant/conversations/${id}`)
    if (selectedId.value === id) { selectedId.value = ''; messages.value = [] }
    await loadSessions()
  } catch (error) { ElMessage.error(error.response?.data?.message || '无法删除会话') }
}

async function sendMessage() {
  if (!canSend.value) return
  if (!selectedId.value) await createSession()
  if (!selectedId.value) return
  const text = draft.value.trim()
  draft.value = ''
  const requestId = crypto.randomUUID()
  currentRequestId.value = requestId
  const assistant = { id: requestId, role: 'ASSISTANT', text: '', status: 'RUNNING', chartPending: false }
  messages.value.push({ id: requestId, role: 'USER', text, status: 'COMPLETED' }, assistant)
  busy.value = true
  const controller = new AbortController()
  streamController.value = controller
  try {
    const response = await fetch('/api/v1/ai/assistant/stream', {
      method: 'POST', signal: controller.signal,
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${localStorage.getItem('token') || ''}` },
      body: JSON.stringify({ conversationId: selectedId.value, clientRequestId: requestId, message: text, consentToExternalProcessing: true, generateChart: chartEnabled.value }),
    })
    if (!response.ok) {
      const payload = await response.json().catch(() => ({}))
      throw new Error(payload.message || `AI 请求失败 (${response.status})`)
    }
    await readEvents(response.body, assistant, controller.signal)
    await loadSessions(selectedId.value)
  } catch (error) {
    if (error.name !== 'AbortError') {
      assistant.status = 'FAILED'
      assistant.error = error.message || 'AI 服务暂时不可用'
      assistant.recoveryAvailable = true
      ElMessage.error(assistant.error)
    }
  } finally {
    if (currentRequestId.value === requestId) {
      busy.value = false
      streamController.value = null
      currentRequestId.value = ''
    }
  }
}

async function readEvents(body, assistant, signal) {
  const reader = body.getReader()
  const decoder = new TextDecoder()
  let buffer = ''
  let terminalEventReceived = false
  while (!signal.aborted) {
    let chunk
    try {
      chunk = await reader.read()
    } catch (error) {
      throw recoverStreamReadFailure(assistant, error, signal)
    }
    const { value, done } = chunk
    if (done) break
    buffer += decoder.decode(value, { stream: true }).replaceAll('\r\n', '\n')
    let split
    while ((split = buffer.indexOf('\n\n')) >= 0) {
      const frame = buffer.slice(0, split)
      buffer = buffer.slice(split + 2)
      let event = 'message'
      let data = ''
      for (const line of frame.split('\n')) {
        if (line.startsWith('event:')) event = line.slice(6).trim()
        if (line.startsWith('data:')) data += line.slice(5).trim()
      }
      if (!data) continue
      const payload = JSON.parse(data)
      if (event === 'content_delta') assistant.text += payload.text || ''
      if (event === 'chart_pending') assistant.chartPending = true
      if (event === 'chart_ready' && payload.chart && messages.value.some(item => item.id === assistant.id)) {
        assistant.chartPending = false
        assistant.status = 'COMPLETED'
        if (!messages.value.some(item => item.id === payload.chart.chartId)) {
          messages.value.push({ id: payload.chart.chartId, role: 'CHART', chartBlockId: payload.blockId,
            chart: payload.chart, status: 'COMPLETED' })
        }
      }
      if (event === 'write_draft_ready' && payload.draft && messages.value.some(item => item.id === assistant.id)) {
        const draft = payload.draft
        initializeDraftInputs(draft)
        if (!messages.value.some(item => item.id === draft.draftId)) {
          messages.value.push({ id: draft.draftId, role: 'DRAFT', draft, status: draft.state })
        }
      }
      if (event === 'write_draft_failed' && messages.value.some(item => item.id === assistant.id)) {
        messages.value.push({ id: `${payload.blockId}-failed`, role: 'DRAFT_FAILED',
          error: payload.message || '草稿已失效，请重新准备变更。' })
      }
      if (event === 'error') {
        assistant.chartPending = false
        assistant.text = ''
        throw new Error(payload.message || 'AI 服务暂时不可用')
      }
      if (event === 'message_end') {
        terminalEventReceived = true
        assistant.chartPending = false
        assistant.status = payload.status === 'completed' ? 'COMPLETED' : 'CANCELLED'
      }
    }
  }
  if (!signal.aborted && !terminalEventReceived) {
    assistant.chartPending = false
    assistant.text = ''
    assistant.status = 'FAILED'
    throw new Error('连接中断，回答未完整。请先检查会话状态，再决定是否重新提问。')
  }
}

function openWriteConfirmation(message) {
  writeConfirmDraft.value = message.draft
  writeConfirmDialogVisible.value = true
  writeConfirmPassword.value = ''
  writeConfirmTemporaryPassword.value = ''
  writeConfirmError.value = ''
  writeConfirmRetry.value = null
}

function focusWriteConfirmPassword() {
  nextTick(() => {
    if (writeConfirmDialogVisible.value && !writeConfirmBusy.value) writeConfirmPasswordInput.value?.focus()
  })
}

watch(writeConfirmRetry, retry => {
  if (!retry) return
  nextTick(() => {
    if (!writeConfirmDialogVisible.value || writeConfirmBusy.value) return
    if (retry.operation === 'ACCOUNT_CREATE') writeConfirmTemporaryPasswordInput.value?.focus()
    else writeConfirmActionButton.value?.$el?.focus?.()
  })
})

function closeWriteConfirmation(done) {
  if (writeConfirmBusy.value) return
  writeConfirmDialogVisible.value = false
  writeConfirmDraft.value = null
  writeConfirmPassword.value = ''
  writeConfirmTemporaryPassword.value = ''
  writeConfirmError.value = ''
  writeConfirmRetry.value = null
  done?.()
}

function draftOperationTitle(operation) {
  return operation === 'GRADE_CREATE' ? '新增成绩'
    : operation === 'GRADE_UPDATE' ? '修改成绩'
      : operation === 'GRADE_DELETE' ? '删除成绩'
        : operation === 'STUDENT_CREATE' ? '新增学生档案'
          : operation === 'STUDENT_UPDATE' ? '修改学生档案'
            : operation === 'STUDENT_DELETE' ? '删除学生档案'
              : operation === 'ACCOUNT_CREATE' ? '新增员工账户'
                : operation === 'ACCOUNT_UPDATE' ? '修改员工账户'
                  : operation === 'ACCOUNT_DELETE' ? '删除员工账户'
                    : operation === 'COURSE_SCOPE_REPLACE' ? '替换教师课程授权'
                      : operation === 'CLASS_SCOPE_REPLACE' ? '替换班级授权' : '变更草稿'
}

function draftStateLabel(state) {
  return state === 'CONFIRMED' ? '待执行' : state === 'EXECUTED' ? '已完成'
    : state === 'INVALIDATED' ? '已失效' : state === 'EXPIRED' ? '已过期'
      : state === 'CANCELLED' ? '已取消' : '待确认'
}

function draftInstruction(operation) {
  if (operation?.startsWith('GRADE_')) return '核对成绩、学分与影响范围。执行时会重新检查授权和记录版本。'
  if (operation === 'STUDENT_DELETE') return '核对学生档案字段。删除时会同时解除该档案的学生账户绑定（如存在）；账户保留并撤销现有登录。学生人数统计将在档案变更成功后更新。'
  if (operation?.startsWith('STUDENT_')) return '核对学生档案字段。学生人数统计将在档案变更成功后更新。'
  if (operation?.startsWith('ACCOUNT_')) return '核对员工账户字段。角色、账户绑定与密码变更仍走专用管理流程。'
  return '核对完整授权集合。确认后会整体替换目标账户现有授权。'
}

function targetLabel(target) {
  const parts = []
  if (target?.name) parts.push(target.name)
  if (target?.student?.name) parts.push(target.student.name)
  if (target?.class?.name) parts.push(target.class.name)
  if (target?.course?.name) parts.push(target.course.name)
  if (target?.term?.name) parts.push(target.term.name)
  if (target?.department?.name) parts.push(target.department.name)
  return parts.length ? parts.join(' · ') : '待确认的变更对象'
}

function draftFields(draft) {
  const before = draft?.before || {}
  const after = draft?.after || {}
  const labels = {
    score: '成绩', gradePoint: '绩点', creditsSnapshot: '学分快照', assessmentType: '考核方式',
    studentNo: '学号', fullName: '姓名', gender: '性别', departmentName: '学院', className: '班级', major: '专业',
    accountBound: '账户绑定',
    businessNo: '工号', username: '用户名', realName: '姓名', email: '邮箱', phone: '手机号', role: '角色', status: '状态',
    grants: '授权集合', removedClassGrants: '将移除的班级授权', removedCourseGrants: '将移除的课程授权',
  }
  return Object.keys(labels).filter(key => key in after || key in before).map(key => ({
    key,
    label: labels[key],
    before: key in before ? displayDraftValue(key, before[key]) : null,
    after: key in after ? displayDraftValue(key, after[key]) : '—',
  }))
}

function confirmationTarget(draft) {
  const after = draft?.targetAfter
  return after && Object.keys(after).length ? after : (draft?.targetBefore || {})
}

function displayDraftValue(key, value) {
  if (key === 'assessmentType') return value === 'EXAM' ? '考试' : value === 'ASSESSMENT' ? '考查' : '—'
  if (value === null || value === undefined) return '—'
  if (key === 'gender') return ({ MALE: '男', FEMALE: '女', OTHER: '其他' })[value] || '—'
  if (key === 'status') return value === 'ACTIVE' ? '启用' : value === 'DISABLED' ? '停用' : value
  if (key === 'accountBound') return value ? '已绑定' : '未绑定'
  if (Array.isArray(value)) return value.length ? value.join('、') : '无'
  return value.toString()
}

function initializeDraftInputs(draft) {
  const names = Array.isArray(draft?.requiresInput) ? draft.requiresInput : []
  draftInputs.value = { ...draftInputs.value, [draft.draftId]: Object.fromEntries(names.map(name => [name, draftInputs.value[draft.draftId]?.[name] || ''])) }
}

function draftInputLabel(name) {
  return ({ studentNo: '学生学号', businessNo: '工号', username: '登录用户名' })[name] || name
}

async function completeDraftDetails(message) {
  const values = draftInputs.value[message.id] || {}
  if ((message.draft.requiresInput || []).some(name => !values[name]?.trim())) return
  draftInputErrors.value = { ...draftInputErrors.value, [message.id]: '' }
  message.detailsBusy = true
  try {
    const { data } = await api.put(`/ai/assistant/write-drafts/${message.id}/details`, values)
    message.draft = data.data
    message.status = data.data.state || 'PREPARED'
    initializeDraftInputs(data.data)
  } catch (error) {
    const text = error.response?.data?.message || '补充信息未保存，请检查内容后重试。'
    draftInputErrors.value = { ...draftInputErrors.value, [message.id]: text }
  } finally { message.detailsBusy = false }
}

async function cancelDraft(message) {
  const draftId = message.draft?.draftId || message.id
  if (!draftId || message.cancelBusy || !['PREPARED', 'CONFIRMED'].includes(message.status)) return
  message.cancelBusy = true
  try {
    const { data } = await api.post(`/ai/assistant/write-drafts/${draftId}/cancel`)
    message.status = data.data.state || 'CANCELLED'
    message.draft = { ...message.draft, state: message.status }
    message.error = ''
    if (writeConfirmRetry.value?.draftId === draftId) writeConfirmRetry.value = null
    ElMessage.success('已取消该变更草稿')
  } catch (error) {
    ElMessage.error(error.response?.data?.message || '无法取消草稿，请重试')
  } finally {
    message.cancelBusy = false
  }
}

function formatDraftExpiry(value) {
  const parsed = Date.parse(value || '')
  return Number.isFinite(parsed) ? new Date(parsed).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }) : '5 分钟后'
}

async function executeWriteConfirmation() {
  const selected = writeConfirmDraft.value
  const password = writeConfirmPassword.value
  const temporaryPassword = writeConfirmTemporaryPassword.value
  const retrying = writeConfirmRetry.value?.draftId === selected?.draftId
  if (!selected || (!retrying && !password) || (selected.operation === 'ACCOUNT_CREATE' && !temporaryPassword) || writeConfirmBusy.value) return
  writeConfirmBusy.value = true
  writeConfirmError.value = ''
  let executionRequest = null
  const card = messages.value.find(item => item.id === selected.draftId)
  try {
    if (retrying) {
      executionRequest = writeConfirmRetry.value
    } else {
      const confirmation = await api.post(`/ai/assistant/write-drafts/${selected.draftId}/confirmations`,
        { currentPassword: password })
      const confirmationToken = confirmation.data.data.confirmationToken
      if (!confirmationToken) throw new Error('确认状态无效，请重新准备草稿。')
      const confirmedDraft = confirmation.data.data
      if (card && confirmedDraft) {
        card.draft = confirmedDraft
        card.status = confirmedDraft.state || 'CONFIRMED'
      }
      executionRequest = {
        draftId: selected.draftId,
        confirmationToken,
        requestId: crypto.randomUUID().replaceAll('-', ''),
        operation: selected.operation,
      }
    }
    const execution = await api.post(`/ai/assistant/write-drafts/${executionRequest.draftId}/execute`, {
      confirmationToken: executionRequest.confirmationToken,
      requestId: executionRequest.requestId,
      ...(selected.operation === 'ACCOUNT_CREATE' ? { temporaryPassword } : {}),
    })
    writeConfirmRetry.value = null
    const resultText = `${draftOperationTitle(selected.operation)}已执行。`
    if (card) {
      card.status = 'EXECUTED'
      card.resultText = resultText
      card.executionResult = execution.data.data
    }
    writeConfirmDraft.value = null
    writeConfirmDialogVisible.value = false
    writeConfirmPassword.value = ''
    writeConfirmTemporaryPassword.value = ''
  } catch (error) {
    writeConfirmPassword.value = ''
    writeConfirmTemporaryPassword.value = ''
    writeConfirmError.value = error.response?.data?.message || error.message || '变更尚未确认，请重新检查草稿。'
    if (executionRequest && (!error.response || error.response.status >= 500)) {
      writeConfirmRetry.value = executionRequest
      writeConfirmError.value = '执行结果暂时无法确认。可在此页面用原请求标识安全重试；刷新或关闭页面后需重新检查草稿。'
    } else if (executionRequest) {
      writeConfirmRetry.value = null
    }
    if (['AI_WRITE_DRAFT_STALE', 'AI_CONFIRMATION_CONSUMED'].includes(error.response?.data?.code)) {
      const card = messages.value.find(item => item.id === selected.draftId)
      if (card) { card.status = 'INVALIDATED'; card.error = writeConfirmError.value }
      writeConfirmDialogVisible.value = false
      writeConfirmDraft.value = null
      writeConfirmPassword.value = ''
      writeConfirmTemporaryPassword.value = ''
      writeConfirmError.value = ''
      writeConfirmRetry.value = null
    }
  } finally {
    writeConfirmBusy.value = false
  }
}

function inlineParts(text) {
  const parts = []
  const pattern = /(\*\*[\s\S]+?\*\*|`[^`]+`)/g
  let cursor = 0
  for (const match of text.matchAll(pattern)) {
    if (match.index > cursor) parts.push({ type: 'text', text: text.slice(cursor, match.index) })
    const token = match[0]
    parts.push({ type: token.startsWith('**') ? 'strong' : 'code', text: token.slice(token.startsWith('**') ? 2 : 1, token.startsWith('**') ? -2 : -1) })
    cursor = match.index + token.length
  }
  if (cursor < text.length) parts.push({ type: 'text', text: text.slice(cursor) })
  return parts
}

function answerBlocks(text) {
  const lines = String(text || '').replaceAll('\r\n', '\n').split('\n')
  const blocks = []
  let index = 0
  const isTableRow = line => (line.includes('|') && line.trim().startsWith('|')) || line.includes('\t')
  const isTableDivider = line => /^\s*\|?\s*:?-{3,}:?\s*(\|\s*:?-{3,}:?\s*)+\|?\s*$/.test(line)
  const cells = line => line.includes('\t')
    ? line.split('\t').map(value => value.trim())
    : line.trim().replace(/^\|/, '').replace(/\|$/, '').split('|').map(value => value.trim())
  const isList = line => /^\s*(?:[-*]\s+|\d+[.)]\s+)/.test(line)

  while (index < lines.length) {
    const line = lines[index].trim()
    if (!line) { index++; continue }
    if (isTableRow(line)) {
      const tableLines = []
      while (index < lines.length && isTableRow(lines[index].trim())) tableLines.push(lines[index++].trim())
      const rows = tableLines.filter(row => !isTableDivider(row)).map(cells).map(row => row.map(inlineParts))
      if (rows.length) blocks.push({ type: 'table', headers: rows[0], rows: rows.slice(1) })
      continue
    }
    const heading = line.match(/^(#{1,3})\s+(.+)$/)
    if (heading) { blocks.push({ type: 'heading', level: heading[1].length, parts: inlineParts(heading[2]) }); index++; continue }
    if (/^(总体概况|分数分布|按课程|按学期|说明)$/.test(line)) {
      blocks.push({ type: 'heading', level: 3, parts: inlineParts(line) })
      index++
      continue
    }
    if (/^[^:：]{1,20}[:：]\s*\S/.test(line)) {
      const items = []
      while (index < lines.length && /^[^:：]{1,20}[:：]\s*\S/.test(lines[index].trim())) {
        const [label, ...value] = lines[index++].trim().split(/[:：]/)
        items.push([
          inlineParts(label.trim().replace(/^[-*]\s+|^\d+[.)]\s+/, '')),
          inlineParts(value.join(':').trim()),
        ])
      }
      blocks.push({ type: 'definition-list', items })
      continue
    }
    if (isList(line)) {
      const items = []
      while (index < lines.length && isList(lines[index].trim())) {
        let item = lines[index++].trim().replace(/^[-*]\s+|^\d+[.)]\s+/, '')
        if (item.length <= 16 && !/[:：,，。.!?]/.test(item) && index < lines.length) {
          const continuation = lines[index].trim()
          if (continuation && !isList(continuation) && !isTableRow(continuation)
            && !/^#{1,3}\s+/.test(continuation) && !/^(总体概况|分数分布|按课程|按学期|说明)$/.test(continuation)) {
            item += `：${continuation}`
            index++
          }
        }
        items.push(inlineParts(item))
      }
      blocks.push({ type: 'list', items })
      continue
    }
    const paragraph = [line]
    index++
    while (index < lines.length && lines[index].trim() && !isTableRow(lines[index].trim())
      && !/^#{1,3}\s+/.test(lines[index].trim()) && !isList(lines[index].trim())) paragraph.push(lines[index++].trim())
    blocks.push({ type: 'paragraph', parts: inlineParts(paragraph.join(' ')) })
  }
  return blocks
}

async function stopStream() {
  const requestId = currentRequestId.value
  if (!requestId) return
  streamController.value?.abort()
  try { await api.post(`/ai/assistant/requests/${requestId}/cancel`) } catch { /* The connection is already stopped locally. */ }
  busy.value = false
}

onMounted(() => { loadSessions() })
onBeforeUnmount(() => {
  streamController.value?.abort()
  writeConfirmPassword.value = ''
  writeConfirmDraft.value = null
  writeConfirmRetry.value = null
})
</script>

<template>
  <section class="assistant-layout" :class="{ 'sessions-hidden': !sessionsVisible }" aria-label="AI 助手">
    <aside v-if="sessionsVisible" class="assistant-sessions">
      <div class="assistant-session-heading">
        <h2>会话</h2>
      </div>
      <div class="assistant-session-list" v-loading="historyBusy">
        <p v-if="historyBusy" class="assistant-session-loading" role="status" aria-live="polite">正在读取会话…</p>
        <div v-if="sessionsLoadError" class="assistant-session-error" role="alert">
          <span>{{ sessionsLoadError }}</span>
          <el-button text type="primary" @click="loadSessions(selectedId)">重试</el-button>
        </div>
        <div v-for="item in sessions" :key="item.conversationId" class="assistant-session-row" :class="{ selected: selectedId === item.conversationId }">
          <button class="assistant-session-select" @click="selectSession(item.conversationId)">
            <strong>{{ item.title || '新会话' }}</strong>
          </button>
          <el-button :icon="Delete" text aria-label="删除会话" title="删除会话" @click.stop="removeSession(item.conversationId)" />
        </div>
        <el-empty v-if="!historyBusy && !sessionsLoadError && !sessions.length" description="暂无会话" :image-size="56" />
      </div>
    </aside>

    <div class="assistant-thread">
      <div class="assistant-thread-top">
        <span>{{ threadTitle }}</span>
        <div class="assistant-thread-tools">
          <el-button class="assistant-toolbar-button" :icon="EditPen" circle aria-label="新建会话" title="新建会话" @click="createSession" />
          <el-button class="assistant-toolbar-button" :icon="Refresh" circle aria-label="刷新会话" title="刷新会话" @click="loadSessions(selectedId)" />
          <el-button class="assistant-toolbar-button" :icon="sessionsVisible ? Fold : Expand" circle :aria-label="sessionsVisible ? '隐藏会话' : '显示会话'" :title="sessionsVisible ? '隐藏会话' : '显示会话'" @click="sessionsVisible = !sessionsVisible" />
        </div>
      </div>
      <div ref="messagesElement" class="assistant-messages" aria-live="polite" aria-relevant="additions text">
        <el-empty v-if="!messages.length" description="回答会显示在这里" />
        <article v-for="message in messages" :key="message.id" class="assistant-message" :class="[message.role === 'USER' ? 'from-user' : 'from-assistant', { 'is-thinking': message.status === 'RUNNING', 'is-chart': message.role === 'CHART' }]">
          <section v-if="message.role === 'DRAFT'" class="assistant-write-draft-card" :aria-labelledby="`draft-title-${message.id}`">
            <div class="assistant-write-draft-heading">
              <div>
                <span class="assistant-message-role">变更预览</span>
                <h3 :id="`draft-title-${message.id}`">{{ draftOperationTitle(message.draft.operation) }}</h3>
              </div>
              <span class="assistant-write-draft-state">{{ draftStateLabel(message.status) }}</span>
            </div>
            <div v-if="message.draft.targetBefore && Object.keys(message.draft.targetBefore).length" class="assistant-write-target">
              <span>原记录</span>
              <strong>{{ targetLabel(message.draft.targetBefore) }}</strong>
            </div>
            <div v-if="message.draft.targetAfter && Object.keys(message.draft.targetAfter).length" class="assistant-write-target">
              <span>{{ message.draft.operation === 'GRADE_CREATE' ? '新增对象' : '变更后对象' }}</span>
              <strong>{{ targetLabel(message.draft.targetAfter) }}</strong>
            </div>
            <dl class="assistant-write-diff">
              <template v-for="field in draftFields(message.draft)" :key="field.key">
                <dt>{{ field.label }}</dt><dd><span v-if="field.before !== null" class="assistant-write-before">{{ field.before }}</span><span v-if="field.before !== null"> → </span><strong>{{ field.after }}</strong></dd>
              </template>
            </dl>
            <div v-if="message.draft.operation === 'ACCOUNT_DELETE'" class="assistant-write-derived">
              <p>将移除的班级授权：{{ message.draft.removedClassGrants?.length ? message.draft.removedClassGrants.join('、') : '无' }}</p>
              <p>将移除的课程授权：{{ message.draft.removedCourseGrants?.length ? message.draft.removedCourseGrants.join('、') : '无' }}</p>
            </div>
            <div v-if="message.draft.affectedClasses?.length" class="assistant-write-scope">
              <span>影响班级</span><strong>{{ message.draft.affectedClasses.map(item => item.name).join('、') }}</strong>
            </div>
            <div v-if="message.draft.requiresInput?.length && ['PREPARED', 'CONFIRMED'].includes(message.status)" class="assistant-draft-inputs" aria-label="补充管理信息">
              <label v-for="field in message.draft.requiresInput" :key="field" class="assistant-draft-input-field">
                <span>{{ draftInputLabel(field) }}</span>
                <el-input v-model="draftInputs[message.id][field]" :aria-label="draftInputLabel(field)"
                  :autocomplete="field === 'username' ? 'username' : 'off'" :disabled="message.detailsBusy"
                  @keydown.enter.prevent="completeDraftDetails(message)" />
              </label>
              <p v-if="draftInputErrors[message.id]" class="assistant-message-error" role="alert">{{ draftInputErrors[message.id] }}</p>
              <el-button type="primary" :loading="message.detailsBusy"
                :disabled="(message.draft.requiresInput || []).some(field => !draftInputs[message.id]?.[field]?.trim())"
                @click="completeDraftDetails(message)">保存补充信息</el-button>
            </div>
            <p v-if="['GRADE_CREATE', 'GRADE_UPDATE', 'GRADE_DELETE'].includes(message.draft.operation)" class="assistant-write-derived">学生学期汇总、GPA 与受影响班级排名将在确认后重新计算。</p>
            <p v-else-if="['STUDENT_CREATE', 'STUDENT_UPDATE', 'STUDENT_DELETE'].includes(message.draft.operation)" class="assistant-write-derived">学生人数统计将在确认后按事务规则更新。</p>
            <p v-else-if="message.draft.operation?.includes('SCOPE')" class="assistant-write-derived">授权集合将整体替换；确认前会再次检查账户角色与所有目标。</p>
            <p v-else-if="message.draft.operation === 'ACCOUNT_DELETE'" class="assistant-write-derived">账户将逻辑删除并撤销其现有授权；账户标识仍保留。</p>
            <p v-else-if="message.draft.operation === 'ACCOUNT_CREATE'" class="assistant-write-derived">临时密码仅在最终确认窗口中输入，新账户首次登录时必须修改密码。</p>
            <p v-if="message.draft.operation === 'STUDENT_DELETE' && message.draft.unbindAccount" class="assistant-write-derived">将同时解除该学生档案的学生账户绑定；账户保留，并撤销该账户现有登录。</p>
            <div class="assistant-write-draft-footer">
              <span>草稿于 {{ formatDraftExpiry(message.draft.expiresAt) }} 失效</span>
              <div class="assistant-write-draft-actions">
                <el-button v-if="['PREPARED', 'CONFIRMED'].includes(message.status) && !message.draft.requiresInput?.length" type="primary" @click="openWriteConfirmation(message)">检查并确认</el-button>
                <strong v-else-if="message.status === 'EXECUTED'" class="assistant-write-result">{{ message.resultText || '变更已完成。' }}</strong>
                <span v-else-if="['PREPARED', 'CONFIRMED'].includes(message.status) && message.draft.requiresInput?.length" role="status">请先补充并保存上方必填信息。</span>
                <span v-else-if="message.status === 'CANCELLED'" role="status">草稿已取消，不会执行。</span>
                <strong v-else class="assistant-message-error" role="status">{{ message.error || '草稿已失效，请重新准备。' }}</strong>
                <el-button v-if="['PREPARED', 'CONFIRMED'].includes(message.status)" text type="danger"
                  :loading="message.cancelBusy" :disabled="message.cancelBusy" @click="cancelDraft(message)">取消草稿</el-button>
              </div>
            </div>
          </section>
          <p v-else-if="message.role === 'DRAFT_FAILED'" class="assistant-message-error" role="alert">{{ message.error }}</p>
          <div v-else-if="message.role === 'REQUEST_STATUS'" class="assistant-request-status">
            <p role="status">{{ requestStatusLabel(message.status) }}</p>
            <el-button v-if="message.recoveryAvailable" text :loading="message.recoveryBusy"
              :disabled="message.recoveryBusy" @click="refreshConversationStatus(message)">再次检查状态</el-button>
          </div>
          <AssistantChart v-if="message.role === 'CHART' && message.chart" :spec="message.chart" :refreshing="refreshingChart" :error-message="message.chartError || ''" @refresh="refreshChart(message)" />
          <div v-else-if="message.role === 'CHART'" class="assistant-chart-history-placeholder">
            <span>图表数据不会保存在历史记录中。</span>
            <el-button text :loading="refreshingChart" :disabled="refreshingChart" @click="refreshChart(message)">重新查询图表</el-button>
            <span v-if="message.chartError" role="alert">{{ message.chartError }}</span>
          </div>
          <p v-if="message.role === 'ASSISTANT' && message.chartPending" class="assistant-chart-pending" role="status">正在准备图表，请稍候…</p>
          <div v-else-if="message.role === 'ASSISTANT' && message.text" class="assistant-answer">
            <template v-for="(block, blockIndex) in answerBlocks(message.text)" :key="`${message.id}-${blockIndex}`">
              <component :is="`h${block.level}`" v-if="block.type === 'heading'" class="assistant-answer-heading">
                <template v-for="(part, partIndex) in block.parts" :key="partIndex">
                  <strong v-if="part.type === 'strong'">{{ part.text }}</strong><code v-else-if="part.type === 'code'">{{ part.text }}</code><span v-else>{{ part.text }}</span>
                </template>
              </component>
              <p v-else-if="block.type === 'paragraph'" class="assistant-answer-paragraph">
                <template v-for="(part, partIndex) in block.parts" :key="partIndex">
                  <strong v-if="part.type === 'strong'">{{ part.text }}</strong><code v-else-if="part.type === 'code'">{{ part.text }}</code><span v-else>{{ part.text }}</span>
                </template>
              </p>
              <ul v-else-if="block.type === 'list'" class="assistant-answer-list">
                <li v-for="(parts, itemIndex) in block.items" :key="itemIndex">
                  <template v-for="(part, partIndex) in parts" :key="partIndex">
                    <strong v-if="part.type === 'strong'">{{ part.text }}</strong><code v-else-if="part.type === 'code'">{{ part.text }}</code><span v-else>{{ part.text }}</span>
                  </template>
                </li>
              </ul>
              <dl v-else-if="block.type === 'definition-list'" class="assistant-answer-definitions">
                <template v-for="(item, itemIndex) in block.items" :key="itemIndex">
                  <dt><template v-for="(part, partIndex) in item[0]" :key="partIndex"><strong v-if="part.type === 'strong'">{{ part.text }}</strong><code v-else-if="part.type === 'code'">{{ part.text }}</code><span v-else>{{ part.text }}</span></template></dt>
                  <dd><template v-for="(part, partIndex) in item[1]" :key="partIndex"><strong v-if="part.type === 'strong'">{{ part.text }}</strong><code v-else-if="part.type === 'code'">{{ part.text }}</code><span v-else>{{ part.text }}</span></template></dd>
                </template>
              </dl>
              <div v-else-if="block.type === 'table'" class="assistant-answer-table-wrap">
                <table class="assistant-answer-table"><thead><tr><th v-for="(cell, cellIndex) in block.headers" :key="cellIndex"><template v-for="(part, partIndex) in cell" :key="partIndex"><strong v-if="part.type === 'strong'">{{ part.text }}</strong><code v-else-if="part.type === 'code'">{{ part.text }}</code><span v-else>{{ part.text }}</span></template></th></tr></thead>
                  <tbody><tr v-for="(row, rowIndex) in block.rows" :key="rowIndex"><td v-for="(cell, cellIndex) in row" :key="cellIndex"><template v-for="(part, partIndex) in cell" :key="partIndex"><strong v-if="part.type === 'strong'">{{ part.text }}</strong><code v-else-if="part.type === 'code'">{{ part.text }}</code><span v-else>{{ part.text }}</span></template></td></tr></tbody>
                </table>
              </div>
            </template>
          </div>
          <p v-else-if="message.text" class="assistant-user-text">{{ message.text }}</p>
          <p v-else-if="message.status === 'RUNNING'" class="assistant-generating" role="status" aria-label="小助手正在思考">
            <span>小助手正在思考</span>
            <span class="assistant-thinking-dots" aria-hidden="true"><i></i><i></i><i></i></span>
          </p>
          <p v-if="message.historical" class="assistant-history-note">历史回答，数据可能已变化；如需最新结果请重新提问。</p>
          <div v-if="message.error" class="assistant-message-error" role="alert">
            <p>{{ message.error }}</p>
            <el-button v-if="message.recoveryAvailable" text :loading="message.recoveryBusy"
              :disabled="message.recoveryBusy" @click="refreshConversationStatus(message)">检查会话状态</el-button>
            <p v-if="message.recoveryError" role="alert">{{ message.recoveryError }}</p>
          </div>
        </article>
      </div>
      <form class="assistant-composer" @submit.prevent="sendMessage">
        <div class="assistant-input-wrap">
          <div class="assistant-composer-tools">
            <el-switch v-model="chartEnabled" inline-prompt active-text="图表" inactive-text="文字" :disabled="busy" aria-label="回答模式：生成图表或仅文字" />
          </div>
          <el-input v-model="draft" type="textarea" :rows="1" :autosize="{ minRows: 1, maxRows: 8 }" maxlength="2000" :disabled="busy" aria-label="消息内容" placeholder="输入消息，回车发送，Shift+回车换行" @keydown.enter.exact.prevent="sendMessage" />
          <el-button v-if="busy" class="assistant-send-button" aria-label="停止生成" title="停止生成" @click="stopStream">停止</el-button>
          <el-button v-else class="assistant-send-button" type="primary" :icon="Promotion" :disabled="!canSend" aria-label="发送" title="发送" native-type="submit" />
        </div>
      </form>
    </div>
  </section>

      <el-dialog v-model="writeConfirmDialogVisible" class="workspace-dialog assistant-write-confirm-dialog" append-to-body :show-close="false"
    :close-on-click-modal="!writeConfirmBusy" :close-on-press-escape="!writeConfirmBusy" :before-close="closeWriteConfirmation"
    @opened="focusWriteConfirmPassword">
    <template #header>
      <div class="assistant-write-dialog-heading">
        <div><span class="assistant-message-role">二次确认</span><h2>确认{{ draftOperationTitle(writeConfirmDraft?.operation) }}</h2></div>
        <el-button text circle :icon="Close" aria-label="关闭确认窗口" :disabled="writeConfirmBusy" @click="closeWriteConfirmation" />
      </div>
    </template>
    <div v-if="writeConfirmDraft" class="assistant-write-dialog-body">
      <p>{{ draftInstruction(writeConfirmDraft.operation) }}</p>
      <div class="assistant-write-dialog-summary">
        <span>{{ targetLabel(confirmationTarget(writeConfirmDraft)) }}</span>
        <template v-if="writeConfirmDraft.operation === 'ACCOUNT_DELETE'">
          <span>工号：{{ writeConfirmDraft.before?.businessNo || '—' }}</span>
          <span>用户名：{{ writeConfirmDraft.before?.username || '—' }}</span>
          <span>角色：{{ writeConfirmDraft.before?.role || '—' }}</span>
          <span>状态：{{ displayDraftValue('status', writeConfirmDraft.before?.status) }}</span>
          <span>将移除的班级授权：{{ writeConfirmDraft.removedClassGrants?.length ? writeConfirmDraft.removedClassGrants.join('、') : '无' }}</span>
          <span>将移除的课程授权：{{ writeConfirmDraft.removedCourseGrants?.length ? writeConfirmDraft.removedCourseGrants.join('、') : '无' }}</span>
        </template>
        <span v-else v-for="field in draftFields(writeConfirmDraft)" :key="field.key">{{ field.label }}：<template v-if="field.before !== null">{{ field.before }} → </template>{{ field.after }}</span>
      </div>
      <template v-if="!writeConfirmRetry">
        <label class="assistant-password-field" for="ai-write-current-password">当前账户密码</label>
        <el-input ref="writeConfirmPasswordInput" id="ai-write-current-password" v-model="writeConfirmPassword" type="password" show-password
          autocomplete="current-password" aria-label="当前账户密码" placeholder="输入当前账户密码" @keydown.enter.prevent="executeWriteConfirmation" />
      </template>
      <template v-if="writeConfirmDraft.operation === 'ACCOUNT_CREATE'">
        <label class="assistant-password-field" for="ai-write-temporary-password">新账户临时密码</label>
        <el-input ref="writeConfirmTemporaryPasswordInput" id="ai-write-temporary-password" v-model="writeConfirmTemporaryPassword" type="password" show-password
          autocomplete="new-password" aria-label="新账户临时密码" placeholder="设置临时密码" @keydown.enter.prevent="executeWriteConfirmation" />
      </template>
      <p v-if="writeConfirmError" class="assistant-message-error" role="alert">{{ writeConfirmError }}</p>
      <p v-if="writeConfirmRetry" class="assistant-write-derived" role="status">当前密码已清除。重试会复用原确认和请求标识；服务器只会返回原结果或拒绝，不会重复写入。</p>
      <p v-if="writeConfirmRetry && writeConfirmDraft.operation === 'ACCOUNT_CREATE'" class="assistant-write-derived">请重新输入临时密码；该密码不会保留在页面状态中。</p>
      <span class="assistant-write-dialog-expiry">草稿于 {{ formatDraftExpiry(writeConfirmDraft.expiresAt) }} 失效</span>
    </div>
    <template #footer>
      <el-button :disabled="writeConfirmBusy" @click="closeWriteConfirmation">取消</el-button>
      <el-button ref="writeConfirmActionButton" type="primary" :loading="writeConfirmBusy"
        :disabled="writeConfirmRetry ? (writeConfirmDraft?.operation === 'ACCOUNT_CREATE' && !writeConfirmTemporaryPassword) : (!writeConfirmPassword || (writeConfirmDraft?.operation === 'ACCOUNT_CREATE' && !writeConfirmTemporaryPassword))"
        @click="executeWriteConfirmation">{{ writeConfirmRetry ? '使用原请求安全重试' : '验证密码并执行' }}</el-button>
    </template>
  </el-dialog>
</template>
