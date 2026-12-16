<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import axios from 'axios'
import AssistantView from './AssistantView.vue'
import OverviewChart from './OverviewChart.vue'
import AdminAccountLifecyclePanel from './AdminAccountLifecyclePanel.vue'
import AdminStudentBatchPanel from './AdminStudentBatchPanel.vue'
import GradeBatchPanel from './GradeBatchPanel.vue'
import {
  ElAlert, ElButton, ElDialog, ElDropdown, ElDropdownItem, ElDropdownMenu, ElIcon,
  ElInput, ElInputNumber, ElMessage, ElMessageBox, ElOption, ElPagination, ElProgress,
  ElCheckbox, ElCheckboxGroup, ElSelect, ElTable, ElTableColumn, ElTag, ElUpload,
} from 'element-plus'
import {
  ArrowDown, CircleCheckFilled, CircleCloseFilled, DataAnalysis, Delete, Download, Edit, ChatDotRound,
  Files, HomeFilled, Reading, School, Tickets, TrendCharts, Upload, User, UserFilled, WarningFilled,
} from '@element-plus/icons-vue'
import {
  auditActionLabel, auditOutcomeLabel, auditRoleLabel, auditTargetLabel,
  filterAuditRows, formatAuditTime,
} from './audit-view.js'

const api = axios.create({ baseURL: '/api/v1' })
api.interceptors.request.use(config => {
  const token = localStorage.getItem('token')
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

const emit = defineEmits(['logout'])
const user = ref(JSON.parse(localStorage.getItem('user') || 'null'))
const active = ref('overview')
const loading = ref(false)
const pageLoadError = ref('')
const catalogLoadError = ref('')
const rows = ref([])
const analytics = ref(null)
const overviewLoadError = ref('')
const summarySnapshot = ref(null)
const summaryFilters = reactive({ termId: '', classId: '', courseId: '' })
const mySummaries = ref([])
const profile = reactive({ username: user.value?.username || '', realName: user.value?.realName || '', email: user.value?.email || '', phone: user.value?.phone || '', role: user.value?.role || '', avatarUrl: null, createdAt: '' })
const avatarUrl = ref('')
let avatarReadWarningShown = false
const options = reactive({ departments: [], classes: [], courses: [], terms: [], students: [], accounts: [] })
const paging = reactive({ page: 1, pageSize: 20, total: 0 })
const filters = reactive({ keyword: '', termId: '', classId: '', courseId: '', scoreMin: '', scoreMax: '' })
const accountFilter = reactive({ keyword: '', role: '', status: '' })
const auditFilters = reactive({ keyword: '', outcome: '', role: '' })
const auditPaging = reactive({ page: 1, pageSize: 20 })
const auditRows = ref([])
const studentFilter = reactive({ keyword: '', classId: '' })
const catalogFilters = reactive({
  departments: { keyword: '' },
  classes: { keyword: '', departmentId: '', entryYear: '' },
  courses: { keyword: '', departmentId: '' },
  terms: { keyword: '', academicYear: '' },
})
const catalogPaging = reactive({
  departments: { page: 1, pageSize: 10, total: 0 },
  classes: { page: 1, pageSize: 10, total: 0 },
  courses: { page: 1, pageSize: 10, total: 0 },
  terms: { page: 1, pageSize: 10, total: 0 },
})
const catalogRows = reactive({ departments: [], classes: [], courses: [], terms: [] })
const forms = reactive({
  grade: { studentId: '', courseId: '', termId: '', credits: null, assessmentType: 'EXAM', score: null },
  foundation: { department: '', departmentId: '', className: '', entryYear: new Date().getFullYear(), termCode: '', termName: '', academicYear: '', termOrder: 1, courseName: '', credits: 3 },
  account: { businessNo: '', username: '', realName: '', password: '', role: 'TEACHER' },
  student: { studentNo: '', fullName: '', major: '', departmentId: '', classId: '' },
  file: null,
  temporaryPassword: '',
})
const fileState = reactive({ uploading: false, progress: 0, report: null, error: '' })
const notices = ref([])
const foundationDialog = reactive({ visible: false, kind: '' })
const studentDetail = reactive({ visible: false, loading: false, student: null, records: [], summaries: [] })
const studentAdminDialog = reactive({ visible: false, saving: false, binding: false, student: null })
const studentAdminError = ref('')
const studentAdminDraft = reactive({ studentNo: '', fullName: '', gender: '', major: '', departmentId: '', classId: '', accountId: '' })
const studentAccountCandidates = ref([])
const studentAccountCandidatesLoading = ref(false)
const studentAdminLoading = ref(false)
const editingGrade = ref(null)
const gradeFormError = ref('')
const scopeDialog = reactive({ visible: false, loading: false, loaded: false, account: null, courseIds: [], classIds: [], savingType: '' })
const accountLifecycle = reactive({ visible: false, account: null, busy: false })
const catalogEditor = reactive({ visible: false, kind: '', item: null, draft: {}, busy: false })
const studentAccountBatch = reactive({ visible: false, mode: 'all', keyword: '', students: [], selectedIds: [], temporaryPassword: '', loading: false, saving: false, report: null })
const password = reactive({ current: '', next: '', verified: false })
const contacts = reactive({ email: '', phone: '' })
const availability = reactive({ username: null, email: null, phone: null })
let requestId = 0
let studentSearchId = 0
let studentDetailRequestId = 0
let studentAdminRequestId = 0
let studentAccountSearchId = 0
let studentBatchSearchId = 0
let scopeDialogRequestId = 0
let noticeSequence = 0
const noticeTimers = new Map()

const roleLabels = { ADMIN: '管理员', TEACHER: '教师', COUNSELOR: '辅导员', STUDENT: '学生' }
const menuMap = {
  ADMIN: [['overview', '概览', HomeFilled], ['accounts', '账户', User], ['students', '学生档案', Reading], ['foundation', '教学资料', School], ['grades', '成绩管理', Files], ['operations', '操作记录', Tickets], ['assistant', 'AI 助手', ChatDotRound]],
  TEACHER: [['overview', '概览', HomeFilled], ['grades', '成绩录入', Files], ['students', '学生成绩', Reading], ['assistant', 'AI 助手', ChatDotRound]],
  COUNSELOR: [['overview', '概览', HomeFilled], ['students', '班级学生', Reading], ['grades', '班级成绩', DataAnalysis], ['assistant', 'AI 助手', ChatDotRound]],
  STUDENT: [['overview', '概览', HomeFilled], ['grades', '我的成绩', Files], ['assistant', 'AI 助手', ChatDotRound]],
}
const menus = computed(() => menuMap[user.value?.role] || [])
const pageTitle = computed(() => ({ overview: '概览', accounts: '账户管理', students: user.value?.role === 'COUNSELOR' ? '班级学生' : '学生档案', foundation: '教学资料', grades: user.value?.role === 'STUDENT' ? '我的成绩' : user.value?.role === 'COUNSELOR' ? '班级成绩' : '成绩管理', operations: '操作记录', assistant: 'AI 助手', profile: '个人中心' })[active.value])
const isAdmin = computed(() => user.value?.role === 'ADMIN')
const canWriteGrades = computed(() => ['ADMIN', 'TEACHER'].includes(user.value?.role))
const isStudent = computed(() => user.value?.role === 'STUDENT')
const accountRows = computed(() => rows.value)
const filteredAuditRows = computed(() => filterAuditRows(auditRows.value, auditFilters))
const pagedAuditRows = computed(() => {
  const start = (auditPaging.page - 1) * auditPaging.pageSize
  return filteredAuditRows.value.slice(start, start + auditPaging.pageSize)
})
const foundationDialogTitles = { department: '新增学院', class: '新增班级', term: '新增学期', course: '新增课程', student: '新增学生档案', staff: '创建教职工账户' }
const foundationDialogTitle = computed(() => foundationDialogTitles[foundationDialog.kind] || '新增资料')
const catalogTitles = { departments: '学院', classes: '班级', courses: '课程', terms: '学期' }
const foundationActions = [
  ['department', '新增学院'], ['class', '新增班级'], ['term', '新增学期'],
  ['course', '新增课程'], ['student', '新增学生档案'], ['staff', '创建教职工账户'],
]
const noticeIcons = { error: CircleCloseFilled, success: CircleCheckFilled, warning: WarningFilled }

watch([() => auditFilters.keyword, () => auditFilters.outcome, () => auditFilters.role], () => {
  auditPaging.page = 1
})

function notify(message, type = 'error') {
  const id = ++noticeSequence
  notices.value.push({ id, message: String(message), type })
  const timer = setTimeout(() => {
    notices.value = notices.value.filter(item => item.id !== id)
    noticeTimers.delete(id)
  }, 3000)
  noticeTimers.set(id, timer)
}

onBeforeUnmount(() => {
  for (const timer of noticeTimers.values()) clearTimeout(timer)
  noticeTimers.clear()
})

async function logOut(identifier = '', revoke = true, expiryMessage = '') {
  clearOverviewMemory()
  if (revoke) {
    try { await api.post('/auth/logout') }
    catch { notify('本地登录状态已清除，服务端注销状态未能确认', 'warning') }
  }
  localStorage.removeItem('token')
  localStorage.removeItem('user')
  if (avatarUrl.value.startsWith('blob:')) URL.revokeObjectURL(avatarUrl.value)
  emit('logout', identifier, expiryMessage)
}

function openView(key) {
  active.value = key
  paging.page = 1
  if (key === 'operations') auditPaging.page = 1
  if (key === 'foundation') {
    for (const kind of Object.keys(catalogPaging)) catalogPaging[kind].page = 1
  }
  if (key !== 'overview') clearOverviewMemory()
  loadView()
}

function clearOverviewMemory() {
  summarySnapshot.value = null
  analytics.value = null
}

async function loadView() {
  const token = localStorage.getItem('token')
  if (!token) return
  const id = ++requestId
  pageLoadError.value = ''
  if (active.value === 'overview') {
    summarySnapshot.value = null
    analytics.value = null
    overviewLoadError.value = ''
  }
  loading.value = true
  if (active.value === 'students' || active.value === 'grades' || active.value === 'accounts') {
    rows.value = []
    paging.total = 0
    if (active.value === 'accounts') options.accounts = []
    if (active.value === 'grades' && isStudent.value) mySummaries.value = []
  }
  if (active.value === 'operations') auditRows.value = []
  if (active.value === 'foundation') {
    catalogLoadError.value = ''
    catalogRows.departments = []
    catalogRows.classes = []
    catalogRows.courses = []
    catalogRows.terms = []
    catalogPaging.departments.total = 0
    catalogPaging.classes.total = 0
    catalogPaging.courses.total = 0
    catalogPaging.terms.total = 0
  }
  if (active.value === 'profile') {
    contacts.email = ''
    contacts.phone = ''
    profile.email = ''
    profile.phone = ''
    profile.createdAt = ''
    availability.username = null
    availability.email = null
    availability.phone = null
    if (avatarUrl.value.startsWith('blob:')) URL.revokeObjectURL(avatarUrl.value)
    avatarUrl.value = ''
    profile.avatarUrl = null
  }
  try {
    if (active.value === 'profile') {
      const { data } = await api.get('/me/profile')
      if (id !== requestId) return
      Object.assign(profile, data.data)
      contacts.email = data.data.email || ''
      contacts.phone = data.data.phone || ''
      await loadAvatarSafely()
      return
    }
    if (active.value === 'operations' && isAdmin.value) {
      const { data } = await api.get('/admin/audit-events', { params: { limit: 500 } })
      if (id !== requestId) return
      auditRows.value = Array.isArray(data.data) ? data.data : (data.data?.items || [])
      const maxPage = Math.max(1, Math.ceil(filteredAuditRows.value.length / auditPaging.pageSize))
      auditPaging.page = Math.min(auditPaging.page, maxPage)
      return
    }
    const optionResponse = await api.get('/scope/options')
    if (id !== requestId) return
    Object.assign(options, optionResponse.data.data)
    if (active.value === 'overview') {
      const params = Object.fromEntries(Object.entries(summaryFilters).filter(([, value]) => value !== ''))
      const { data } = await api.get('/ai/assistant/summary', { params })
      if (id !== requestId) return
      analytics.value = data.data.metrics
      summarySnapshot.value = data.data
      rows.value = []
      return
    }
    if (active.value === 'accounts' && isAdmin.value) {
      const accountParams = Object.fromEntries(Object.entries(accountFilter).filter(([, value]) => value !== ''))
      accountParams.page = paging.page
      accountParams.pageSize = paging.pageSize
      const { data } = await api.get('/admin/accounts', { params: accountParams })
      if (id !== requestId) return
      rows.value = data.data.items
      paging.total = data.data.total
      return
    }
    if (active.value === 'foundation') {
      const [departments, classes, courses, terms] = await Promise.all([
        api.get('/admin/departments', { params: catalogPageParams('departments') }),
        api.get('/admin/classes', { params: catalogPageParams('classes') }),
        api.get('/admin/courses', { params: catalogPageParams('courses') }),
        api.get('/admin/terms', { params: catalogPageParams('terms') }),
      ])
      if (id !== requestId) return
      catalogRows.departments = departments.data.data.items
      catalogRows.classes = classes.data.data.items
      catalogRows.courses = courses.data.data.items
      catalogRows.terms = terms.data.data.items
      catalogPaging.departments.total = departments.data.data.total
      catalogPaging.classes.total = classes.data.data.total
      catalogPaging.courses.total = courses.data.data.total
      catalogPaging.terms.total = terms.data.data.total
      rows.value = []
      paging.total = 0
      return
    }
    if (active.value === 'students') {
      const path = isAdmin.value ? '/admin/students' : '/students'
      const studentParams = Object.fromEntries(Object.entries(studentFilter).filter(([, value]) => value !== ''))
      studentParams.page = paging.page
      studentParams.pageSize = paging.pageSize
      const { data } = await api.get(path, { params: studentParams })
      if (id !== requestId) return
      rows.value = data.data.items
      paging.total = data.data.total
      return
    }
    if (canWriteGrades.value) await searchStudents('')
    const params = Object.fromEntries(Object.entries(filters).filter(([, value]) => value !== ''))
    params.page = paging.page
    params.pageSize = paging.pageSize
    const { data } = await api.get(isStudent.value ? '/me/grades' : '/grades', { params })
    if (id !== requestId) return
    rows.value = data.data.items
    paging.total = data.data.total
    if (isStudent.value) {
      const summaryResponse = await api.get('/me/grade-summary', { params: { termId: filters.termId || undefined } })
      if (id !== requestId) return
      mySummaries.value = summaryResponse.data.data.summaries
    }
  } catch (err) {
    if (id !== requestId) return
    if (err.response?.status === 401) logOut(user.value?.username || '', false, '登录已过期，请重新登录')
    else {
      if (active.value === 'overview') overviewLoadError.value = err.response?.data?.message || '概览暂时无法读取，请重试。'
      else if (active.value === 'profile') pageLoadError.value = err.response?.data?.message || '个人资料暂时无法读取，请重试。'
      else if (active.value === 'foundation') {
        catalogLoadError.value = err.response?.data?.message || '教学资料目录暂时无法读取，请重试。'
        catalogRows.departments = []
        catalogRows.classes = []
        catalogRows.courses = []
        catalogRows.terms = []
        catalogPaging.departments.total = 0
        catalogPaging.classes.total = 0
        catalogPaging.courses.total = 0
        catalogPaging.terms.total = 0
      }
      else if (active.value === 'accounts') {
        pageLoadError.value = err.response?.data?.message || '账户目录暂时无法读取，请重试。'
        options.accounts = []
        rows.value = []
        paging.total = 0
      } else if (active.value === 'operations') {
        pageLoadError.value = err.response?.data?.message || '操作记录暂时无法读取，请重试。'
        auditRows.value = []
        auditPaging.page = 1
      } else if (active.value === 'grades') {
        pageLoadError.value = err.response?.data?.message || '成绩暂时无法读取，请重试。'
        rows.value = []
        paging.total = 0
        if (isStudent.value) mySummaries.value = []
      } else if (active.value === 'students') {
        pageLoadError.value = err.response?.data?.message || '学生目录暂时无法读取，请重试。'
        rows.value = []
        paging.total = 0
      } else notify(err.response?.data?.message || '数据暂时无法读取')
    }
  } finally {
    if (id === requestId) loading.value = false
  }
}

function catalogPageParams(kind) {
  const filter = catalogFilters[kind] || {}
  const params = { page: catalogPaging[kind].page, pageSize: catalogPaging[kind].pageSize }
  for (const [key, value] of Object.entries(filter)) {
    if (value !== '' && value !== null && value !== undefined) params[key] = value
  }
  return params
}

function catalogCountLabel(kind, items) {
  if (loading.value || catalogLoadError.value) return '数量未知'
  return `${catalogPaging[kind]?.total ?? items.length} 项`
}

function searchCatalog(kind) {
  catalogPaging[kind].page = 1
  loadView()
}

function changeCatalogPage(kind, page) {
  catalogPaging[kind].page = page
  loadView()
}

function catalogSearchPlaceholder(kind) {
  return kind === 'terms' ? '搜索学期名称、编码或学年' : `搜索${catalogTitles[kind]}名称`
}

const catalogAcademicYears = computed(() => {
  const years = new Set()
  for (const term of options.terms || []) {
    if (term?.academic_year) years.add(term.academic_year)
  }
  for (const term of catalogRows.terms || []) {
    if (term?.academic_year) years.add(term.academic_year)
  }
  return [...years].sort().reverse()
})

watch(() => [summaryFilters.termId, summaryFilters.classId, summaryFilters.courseId], () => {
  if (active.value === 'overview') loadView()
})
watch(() => [forms.grade.studentId, forms.grade.courseId, forms.grade.termId, forms.grade.score, forms.grade.credits], () => {
  if (!gradeFormError.value) return
  const missing = gradeRequiredFields().filter(field => field.value === null || field.value === undefined || field.value === '')
  gradeFormError.value = missing.length ? `请填写${missing.map(field => field.label).join('、')}` : ''
  updateGradeFormAccessibility(missing)
})
async function loadAvatar() {
  if (avatarUrl.value.startsWith('blob:')) URL.revokeObjectURL(avatarUrl.value)
  avatarUrl.value = ''
  if (!profile.avatarUrl) return
  const image = await api.get('/me/avatar', { responseType: 'blob' })
  avatarUrl.value = URL.createObjectURL(image.data)
}
async function loadAvatarSafely() {
  try {
    await loadAvatar()
    avatarReadWarningShown = false
  }
  catch {
    avatarUrl.value = ''
    if (!avatarReadWarningShown) notify('头像暂时无法读取，已显示默认头像', 'warning')
    avatarReadWarningShown = true
  }
}
function handleAvatarError() {
  if (avatarUrl.value.startsWith('blob:')) URL.revokeObjectURL(avatarUrl.value)
  avatarUrl.value = ''
  if (!avatarReadWarningShown) notify('头像暂时无法显示，已显示默认头像', 'warning')
  avatarReadWarningShown = true
}
async function searchStudents(keyword = '') {
  if (!canWriteGrades.value) return
  const searchId = ++studentSearchId
  try {
    const path = isAdmin.value ? '/admin/students' : '/students'
    const { data } = await api.get(path, { params: { page: 1, pageSize: 100, keyword: keyword || undefined } })
    if (searchId === studentSearchId) options.students = data.data.items
  } catch (err) {
    if (searchId === studentSearchId) notify(err.response?.data?.message || '学生选项暂时无法读取')
  }
}

async function openStudentDetail(student) {
  const request = ++studentDetailRequestId
  studentDetail.student = student
  studentDetail.records = []
  studentDetail.summaries = []
  studentDetail.visible = true
  studentDetail.loading = true
  try {
    const { data } = await api.get(`/students/${student.id}/grade-summary`)
    if (request !== studentDetailRequestId) return
    studentDetail.records = data.data.records
    studentDetail.summaries = data.data.summaries
  } catch (err) {
    if (request === studentDetailRequestId) notify(err.response?.data?.message || '学生成绩详情暂时无法读取')
  } finally {
    if (request === studentDetailRequestId) studentDetail.loading = false
  }
}

async function openStudentAdmin(student) {
  const request = ++studentAdminRequestId
  studentAdminError.value = ''
  studentAdminDialog.student = student
  studentAdminLoading.value = true
  studentAdminDialog.visible = true
  Object.assign(studentAdminDraft, {
    studentNo: student.student_no || '', fullName: student.full_name || '',
    gender: student.gender || '', major: student.major || '',
    departmentId: String(student.department_id || ''), classId: String(student.class_id || ''),
    accountId: student.account_id == null ? '' : String(student.account_id),
  })
  studentAccountCandidatesLoading.value = true
  try {
    const accountResponse = await api.get('/admin/accounts', { params: { role: 'STUDENT', page: 1, pageSize: 100, keyword: student.student_no } })
    if (request !== studentAdminRequestId) return
    const { data } = accountResponse
    const accounts = Array.isArray(data.data) ? data.data : (data.data.items || [])
    studentAccountCandidates.value = accounts.filter(account => !account.student_id || String(account.student_id) === String(student.id))
  } catch (error) {
    if (request !== studentAdminRequestId) return
    studentAccountCandidates.value = []
    notify(error.response?.data?.message || '学生账户选项暂时无法读取')
  } finally { if (request === studentAdminRequestId) { studentAccountCandidatesLoading.value = false; studentAdminLoading.value = false } }
}

const bindableStudentAccounts = computed(() => studentAccountCandidates.value.filter(account => account.role === 'STUDENT'))

async function searchStudentAccountCandidates(keyword = '') {
  const searchId = ++studentAccountSearchId
  studentAccountCandidatesLoading.value = true
  try {
    const { data } = await api.get('/admin/accounts', { params: { role: 'STUDENT', page: 1, pageSize: 100, keyword: keyword.trim() || undefined } })
    if (searchId !== studentAccountSearchId) return
    const accounts = Array.isArray(data.data) ? data.data : (data.data.items || [])
    studentAccountCandidates.value = accounts.filter(account => !account.student_id || String(account.student_id) === String(studentAdminDialog.student?.id))
  } catch (error) {
    if (searchId === studentAccountSearchId) {
      studentAccountCandidates.value = []
      notify(error.response?.data?.message || '学生账户选项暂时无法读取')
    }
  } finally { if (searchId === studentAccountSearchId) studentAccountCandidatesLoading.value = false }
}

async function saveStudentAdminProfile() {
  const student = studentAdminDialog.student
  if (!student || studentAdminDialog.saving) return
  studentAdminError.value = ''
  studentAdminDialog.saving = true
  try {
    await api.patch(`/admin/students/${student.id}`, {
      studentNo: studentAdminDraft.studentNo.trim(), fullName: studentAdminDraft.fullName.trim(),
      gender: studentAdminDraft.gender || null, major: studentAdminDraft.major.trim(),
      departmentId: studentAdminDraft.departmentId, classId: studentAdminDraft.classId,
    })
    notify('学生档案已更新', 'success')
    studentAdminDialog.visible = false
    await loadView()
  } catch (error) {
    studentAdminError.value = error.response?.data?.message || '学生档案更新失败'
  } finally { studentAdminDialog.saving = false }
}

async function saveStudentAccountBinding() {
  const student = studentAdminDialog.student
  if (!student || studentAdminDialog.binding) return
  studentAdminDialog.binding = true
  try {
    await api.put(`/admin/students/${student.id}/account`, { accountId: studentAdminDraft.accountId || null })
    notify(studentAdminDraft.accountId ? '学生账户已绑定' : '学生账户已解除绑定', 'success')
    studentAdminDialog.visible = false
    await loadView()
  } catch (error) {
    notify(error.response?.data?.message || '学生账户绑定更新失败')
  } finally { studentAdminDialog.binding = false }
}

async function deleteStudentProfile() {
  const student = studentAdminDialog.student
  if (!student) return
  try {
    await ElMessageBox.confirm(`删除学生档案“${student.student_no} · ${student.full_name}”？已有成绩或账户绑定会阻止删除。`, '删除学生档案', { type: 'warning', confirmButtonText: '删除档案', cancelButtonText: '取消' })
  } catch { return }
  try {
    await api.delete(`/admin/students/${student.id}`)
    notify('学生档案已删除', 'success')
    studentAdminDialog.visible = false
    await loadView()
  } catch (error) {
    notify(error.response?.data?.message || '学生档案删除失败')
  }
}

async function openScopeDialog(account) {
  const request = ++scopeDialogRequestId
  Object.assign(scopeDialog, { visible: true, loading: true, loaded: false, account, courseIds: [], classIds: [], savingType: '' })
  try {
    const classRequest = api.get(`/admin/accounts/${account.id}/class-scope`)
    const requests = account.role === 'TEACHER'
      ? [api.get(`/admin/accounts/${account.id}/course-scope`), classRequest]
      : [classRequest]
    const responses = await Promise.all(requests)
    if (request !== scopeDialogRequestId) return
    if (account.role === 'TEACHER') {
      scopeDialog.courseIds = responses[0].data.data.courseIds.map(String)
      scopeDialog.classIds = responses[1].data.data.classIds.map(String)
    } else {
      scopeDialog.classIds = responses[0].data.data.classIds.map(String)
    }
    scopeDialog.loaded = true
  } catch (err) {
    if (request === scopeDialogRequestId) notify(err.response?.data?.message || '授权范围暂时无法读取')
  } finally {
    if (request === scopeDialogRequestId) scopeDialog.loading = false
  }
}

async function openAccountLifecycle(account) {
  accountLifecycle.visible = true
  accountLifecycle.account = account
  accountLifecycle.busy = true
  try {
    const { data } = await api.get('/admin/accounts/' + account.id)
    accountLifecycle.account = data.data
  } catch (err) {
    accountLifecycle.visible = false
    notify(err.response?.data?.message || '账户详情暂时无法读取')
  } finally {
    accountLifecycle.busy = false
  }
}

function openStudentAccountBatch() {
  Object.assign(studentAccountBatch, { visible: true, mode: 'all', keyword: '', students: [], selectedIds: [], temporaryPassword: '', loading: false, saving: false, report: null })
}

function focusStudentAccountBatchMode() {
  document.querySelector('.student-account-batch-dialog input[type="radio"]')?.focus()
}

async function searchBatchStudents(keyword = studentAccountBatch.keyword) {
  const request = ++studentBatchSearchId
  studentAccountBatch.loading = true
  try {
    const { data } = await api.get('/admin/students', { params: { page: 1, pageSize: 100, keyword: keyword.trim() || undefined } })
    if (request === studentBatchSearchId) studentAccountBatch.students = data.data.items
  } catch (err) {
    if (request === studentBatchSearchId) {
      studentAccountBatch.students = []
      notify(err.response?.data?.message || '学生档案选项暂时无法读取')
    }
  } finally {
    if (request === studentBatchSearchId) studentAccountBatch.loading = false
  }
}

async function generateStudentAccounts() {
  if (studentAccountBatch.saving || !studentAccountBatch.temporaryPassword) return
  if (studentAccountBatch.mode === 'selected' && !studentAccountBatch.selectedIds.length) {
    notify('请先选择至少一名学生')
    return
  }
  studentAccountBatch.saving = true
  studentAccountBatch.report = null
  try {
    const body = studentAccountBatch.mode === 'all'
      ? { allUnbound: true, temporaryPassword: studentAccountBatch.temporaryPassword }
      : { studentIds: studentAccountBatch.selectedIds, temporaryPassword: studentAccountBatch.temporaryPassword }
    const { data } = await api.post('/admin/student-accounts', body)
    studentAccountBatch.report = data.data
    studentAccountBatch.temporaryPassword = ''
    notify(`学生账户生成完成：新增 ${data.data.created}，跳过 ${data.data.skipped}，失败 ${data.data.failed}`, data.data.failed ? 'warning' : 'success')
    await loadView()
  } catch (err) {
    notify(err.response?.data?.message || '学生账户批次未完成，未应用部分创建结果')
  } finally {
    studentAccountBatch.saving = false
  }
}

async function saveAdminAccountProfile(payload) {
  if (accountLifecycle.busy || !accountLifecycle.account) return
  accountLifecycle.busy = true
  try {
    const { data } = await api.patch('/admin/accounts/' + payload.id, {
      realName: payload.realName, email: payload.email, phone: payload.phone,
    })
    // PATCH currently returns { updated: true }; keep the open detail panel in sync even without a replacement row.
    accountLifecycle.account = data.data.account || {
      ...accountLifecycle.account,
      realName: payload.realName,
      email: payload.email,
      phone: payload.phone,
    }
    notify('账户资料已更新', 'success')
    await loadView()
  } catch (err) {
    notify(err.response?.data?.message || '账户资料更新失败')
  } finally {
    accountLifecycle.busy = false
  }
}

async function removeAdminAccount(account, unbindStudent = false) {
  if (accountLifecycle.busy || !account) return
  accountLifecycle.busy = true
  try {
    if (unbindStudent) {
      const studentId = account.studentId ?? account.student_id
      if (studentId) {
        try {
          await api.put(`/admin/students/${studentId}/account`, { accountId: null })
          accountLifecycle.account = { ...accountLifecycle.account, studentId: null, student_id: null }
        } catch (err) {
          notify(err.response?.data?.message || '解除学生档案绑定失败')
          return
        }
      }
    }
    await api.delete('/admin/accounts/' + account.id)
    accountLifecycle.visible = false
    accountLifecycle.account = null
    notify('账户已逻辑删除', 'success')
    await loadView()
  } catch (err) {
    notify(err.response?.data?.message || '账户删除失败')
  } finally {
    accountLifecycle.busy = false
  }
}

async function changeAdminAccountControl(payload, endpoint, body, successMessage) {
  if (accountLifecycle.busy || !payload?.id) return
  accountLifecycle.busy = true
  try {
    await api.put('/admin/accounts/' + payload.id + '/' + endpoint, body)
    const { data } = await api.get('/admin/accounts/' + payload.id)
    accountLifecycle.account = data.data
    notify(successMessage, 'success')
    await loadView()
  } catch (err) {
    notify(err.response?.data?.message || '账户操作失败')
  } finally {
    accountLifecycle.busy = false
  }
}

function changeAdminAccountRole(payload) {
  return changeAdminAccountControl(payload, 'role', { role: payload.role }, '账户角色已更新')
}

function changeAdminAccountStatus(payload) {
  return changeAdminAccountControl(payload, 'status', { status: payload.status }, '账户状态已更新')
}

function resetAdminAccountPassword(payload) {
  return changeAdminAccountControl(payload, 'password', { newPassword: payload.newPassword }, '账户密码已重置')
}

async function saveAccountScope(scopeType) {
  if (!scopeDialog.loaded || scopeDialog.savingType) return
  scopeDialog.savingType = scopeType
  const courseScope = scopeType === 'course'
  const field = courseScope ? 'courseIds' : 'classIds'
  try {
    const { data } = await api.put(`/admin/accounts/${scopeDialog.account.id}/${field === 'courseIds' ? 'course-scope' : 'class-scope'}`, { [field]: scopeDialog[field] })
    scopeDialog[field] = data.data[field].map(String)
    ElMessage.success(courseScope ? '课程授权已更新' : '班级授权已更新')
  } catch (err) {
    notify(err.response?.data?.message || '授权范围更新失败')
  } finally {
    scopeDialog.savingType = ''
  }
}

function closeScopeDialog() {
  scopeDialogRequestId++
  scopeDialog.loaded = false
  scopeDialog.loading = false
  scopeDialog.savingType = ''
}

function termLabel(termId) {
  return options.terms.find(term => String(term.id) === String(termId))?.name || `学期 ${termId}`
}

async function run(action, successText, refresh = true) {
  try {
    await action()
    ElMessage.success(successText)
    if (refresh) await loadView()
    return true
  } catch (err) {
    if (err.response?.status === 401) logOut(user.value?.username || '', false, '登录已过期，请重新登录')
    else notify(err.response?.data?.message || '操作失败')
    return false
  }
}

function gradeRequiredFields() {
  return [
    { label: '学生', value: forms.grade.studentId, selector: '.grade-form > label:nth-child(1) input' },
    { label: '课程', value: forms.grade.courseId, selector: '.grade-form > label:nth-child(2) input' },
    { label: '学期', value: forms.grade.termId, selector: '.grade-form > label:nth-child(3) input' },
    { label: '成绩', value: forms.grade.score, selector: '.grade-form > label:nth-child(5) input' },
    { label: '学分', value: forms.grade.credits, selector: '.grade-form > label:nth-child(6) input' },
  ]
}

function updateGradeFormAccessibility(missingFields) {
  const missingSelectors = new Set(missingFields.map(field => field.selector))
  for (const field of gradeRequiredFields()) {
    const control = document.querySelector(field.selector)
    if (!control) continue
    if (missingSelectors.has(field.selector)) {
      control.setAttribute('aria-invalid', 'true')
      control.setAttribute('aria-describedby', 'grade-form-error')
    } else {
      control.removeAttribute('aria-invalid')
      control.removeAttribute('aria-describedby')
    }
  }
}

async function addGrade() {
  const body = { ...forms.grade }
  const requiredFields = gradeRequiredFields()
  const missingFields = requiredFields.filter(field => field.value === null || field.value === undefined || field.value === '')
  if (missingFields.length) {
    gradeFormError.value = `请填写${missingFields.map(field => field.label).join('、')}`
    await nextTick()
    updateGradeFormAccessibility(missingFields)
    document.querySelector(missingFields[0].selector)?.focus()
    return
  }
  gradeFormError.value = ''
  updateGradeFormAccessibility([])
  const result = editingGrade.value
    ? run(() => api.patch(`/grades/${editingGrade.value.id}`, { ...body, version: editingGrade.value.version }), '成绩已更新')
    : run(() => api.post('/grades', body), '成绩已保存')
  if (await result) {
    cancelGradeEdit()
  }
}

function editGrade(row) {
  editingGrade.value = { id: row.id, version: row.version }
  Object.assign(forms.grade, {
    studentId: row.student_id,
    courseId: optionValue(options.courses, row.course_id),
    termId: optionValue(options.terms, row.term_id),
    credits: row.credits_snapshot,
    assessmentType: row.assessment_type,
    score: row.score_value,
  })
  const existing = options.students.some(student => String(student.id) === String(row.student_id))
  if (!existing) options.students.push({ id: row.student_id, student_no: row.student_no, full_name: row.full_name })
  document.getElementById('grade-entry')?.scrollIntoView({ behavior: 'smooth' })
}

function optionValue(items, id) {
  return items.find(item => String(item.id) === String(id))?.id ?? id
}

function cancelGradeEdit() {
  editingGrade.value = null
  gradeFormError.value = ''
  updateGradeFormAccessibility([])
  Object.assign(forms.grade, { studentId: '', courseId: '', termId: '', credits: null, assessmentType: 'EXAM', score: null })
}

async function deleteGrade(row) {
  try {
    await ElMessageBox.confirm(`确认删除 ${row.student_no} · ${row.course_name} 的成绩记录？`, '删除成绩', { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' })
    await run(() => api.delete(`/grades/${row.id}`, { params: { version: row.version } }), '成绩已删除')
  } catch (err) {
    if (err !== 'cancel' && err !== 'close') notify(err.response?.data?.message || '删除成绩失败')
  }
}

async function createDepartment() { return run(() => api.post('/admin/departments', { name: forms.foundation.department }), '学院已添加') }
async function createClass() { return run(() => api.post('/admin/classes', { name: forms.foundation.className, entryYear: forms.foundation.entryYear, departmentId: forms.foundation.departmentId }), '班级已添加') }
async function createTerm() { return run(() => api.post('/admin/terms', { code: forms.foundation.termCode, name: forms.foundation.termName, academicYear: forms.foundation.academicYear, termOrder: forms.foundation.termOrder }), '学期已添加') }
async function createCourse() { return run(() => api.post('/admin/courses', { name: forms.foundation.courseName, defaultCredits: forms.foundation.credits, departmentId: forms.foundation.departmentId }), '课程已添加') }
async function createStudent() { return run(() => api.post('/admin/students', { studentNo: forms.student.studentNo, fullName: forms.student.fullName, major: forms.student.major, departmentId: forms.student.departmentId, classId: forms.student.classId }), '学生档案已添加') }
async function createStaff() { return run(() => api.post('/admin/accounts', { businessNo: forms.account.businessNo, username: forms.account.username, realName: forms.account.realName, password: forms.account.password, role: forms.account.role }), '账户已创建') }

function openFoundationDialog(kind) {
  foundationDialog.kind = kind
  foundationDialog.visible = true
}

function clearFoundationPassword() {
  forms.account.password = ''
}

async function submitFoundationDialog() {
  const submitters = { department: createDepartment, class: createClass, term: createTerm, course: createCourse, student: createStudent, staff: createStaff }
  const submit = submitters[foundationDialog.kind]
  if (submit && await submit()) foundationDialog.visible = false
}

function catalogDraft(kind, item) {
  return {
    name: item.name || '',
    entryYear: item.entry_year ?? item.entryYear ?? new Date().getFullYear(),
    departmentId: item.department_id ?? item.departmentId ?? '',
    defaultCredits: Number(item.default_credits ?? item.defaultCredits ?? 0),
    academicYear: item.academic_year ?? item.academicYear ?? '',
    termOrder: item.term_order ?? item.termOrder ?? 1,
  }
}

async function openCatalogEditor(kind, row) {
  catalogEditor.kind = kind
  catalogEditor.item = null
  catalogEditor.draft = {}
  catalogEditor.busy = true
  catalogEditor.visible = true
  try {
    const { data } = await api.get(`/admin/${kind}/${row.id}`)
    catalogEditor.item = data.data
    catalogEditor.draft = catalogDraft(kind, data.data)
  } catch (error) {
    catalogEditor.visible = false
    notify(error.response?.data?.message || '教学资料详情无法读取')
  } finally {
    catalogEditor.busy = false
  }
}

async function saveCatalogEdit() {
  if (!catalogEditor.item || catalogEditor.busy) return
  const { kind, item, draft } = catalogEditor
  const body = { name: draft.name }
  if (kind === 'classes') Object.assign(body, { entryYear: draft.entryYear, departmentId: draft.departmentId })
  if (kind === 'courses') Object.assign(body, { defaultCredits: draft.defaultCredits, departmentId: draft.departmentId })
  if (kind === 'terms') Object.assign(body, { academicYear: draft.academicYear, termOrder: draft.termOrder })
  catalogEditor.busy = true
  try {
    await api.patch(`/admin/${kind}/${item.id}`, body)
    catalogEditor.visible = false
    notify(`${catalogTitles[kind]}资料已更新`, 'success')
    await loadView()
  } catch (error) {
    notify(error.response?.data?.message || `${catalogTitles[kind]}资料更新失败`)
  } finally {
    catalogEditor.busy = false
  }
}

async function deleteCatalogItem(kind, row) {
  try {
    await ElMessageBox.confirm(`确定删除${catalogTitles[kind]}“${row.name}”吗？系统会先检查关联资料。`, `删除${catalogTitles[kind]}`, {
      confirmButtonText: '确认删除', cancelButtonText: '取消', type: 'warning',
    })
  } catch { return }
  try {
    await api.delete(`/admin/${kind}/${row.id}`)
    notify(`${catalogTitles[kind]}已删除`, 'success')
    await loadView()
  } catch (error) {
    notify(error.response?.data?.message || error.response?.data?.code || `${catalogTitles[kind]}删除失败`)
  }
}

function onFileChange(file) {
  forms.file = file?.raw || null
  fileState.report = null
  fileState.error = ''
}

async function parseDownloadFailure(error) {
  const response = error.response
  let payload = response?.data
  if (payload instanceof Blob) {
    try { payload = JSON.parse(await payload.text()) }
    catch { payload = null }
  } else if (typeof payload === 'string') {
    try { payload = JSON.parse(payload) }
    catch { payload = null }
  }
  return {
    expired: response?.status === 401,
    message: payload?.message || '下载失败，请检查筛选条件后重试',
  }
}

async function downloadFile(path, name, params) {
  try {
    const { data } = await api.get(path, { params, responseType: 'blob' })
    const url = URL.createObjectURL(data)
    const link = document.createElement('a')
    link.href = url
    link.download = name
    link.click()
    setTimeout(() => URL.revokeObjectURL(url), 1000)
  } catch (err) {
    const failure = await parseDownloadFailure(err)
    if (failure.expired) logOut(user.value?.username || '', false, '登录已过期，请重新登录')
    else notify(failure.message)
  }
}

async function importFile() {
  if (!forms.file) return
  const accountImport = active.value === 'accounts' && isAdmin.value
  const form = new FormData()
  form.append('file', forms.file)
  const path = accountImport ? '/admin/accounts/import' : '/grades/import'
  if (accountImport) form.append('temporaryPassword', forms.temporaryPassword)
  fileState.uploading = true
  fileState.report = null
  fileState.error = ''
  try {
    const { data } = await api.post(path, form, { onUploadProgress: e => { if (e.total) fileState.progress = Math.round(e.loaded * 100 / e.total) } })
    fileState.report = data.data
    ElMessage.success('导入完成')
    await loadView()
  } catch (err) {
    if (err.response?.status === 401) logOut(user.value?.username || '', false, '登录已过期，请重新登录')
    else fileState.error = err.response?.data?.message || '导入失败，请检查文件并重试'
  } finally { fileState.uploading = false; if (accountImport) forms.temporaryPassword = '' }
}

async function saveContacts() { await run(() => api.patch('/me/contact', { email: contacts.email || null, phone: contacts.phone || null }), '联系方式已更新') }
async function checkAvailability(field, value) {
  if (!value?.trim()) return notify('请先填写要检查的内容', 'warning')
  try {
    const { data } = await api.get('/me/availability', { params: { field, value } })
    availability[field] = data.data.available
  } catch (err) { notify(err.response?.data?.message || '检查失败') }
}
async function changeUsername() {
  try {
    const { data } = await api.patch('/me/username', { username: profile.username })
    if (data.data.requiresLogin) logOut(profile.username, false)
  } catch (err) { notify(err.response?.data?.message || '用户名更新失败') }
}
async function verifyPassword() {
  try { await api.post('/me/password-verifications', { password: password.current }); password.verified = true; ElMessage.success('密码验证通过') }
  catch (err) { password.verified = false; notify(err.response?.data?.message || '密码验证失败') }
}
async function changePassword() {
  try {
    await api.put('/me/password', { oldPassword: password.current, newPassword: password.next })
    logOut('', false)
  } catch (err) { notify(err.response?.data?.message || '密码更新失败') }
}
async function updateAvatar(file) {
  const body = new FormData()
  body.append('file', file.raw)
  await run(() => api.post('/me/avatar', body), '头像已更新')
}
async function removeAvatar() { await run(() => api.delete('/me/avatar'), '默认头像已恢复') }

onMounted(async () => {
  if (!localStorage.getItem('token')) return
  try {
    user.value = (await api.get('/me')).data.data
  } catch (err) {
    notify(err.response?.data?.message || '当前登录状态无法读取，请重新登录')
    logOut()
    return
  }
  localStorage.setItem('user', JSON.stringify(user.value))
  Object.assign(profile, user.value)
  await loadAvatarSafely()
  await loadView()
})
</script>

<template>
  <div class="new-shell">
    <aside class="new-sidebar">
      <a class="new-brand" href="#overview" @click.prevent="openView('overview')">
        <span class="brand-mark"><el-icon><Reading /></el-icon></span>
        <span>学务管理</span>
      </a>
      <p class="nav-caption">工作区</p>
      <nav class="new-nav" aria-label="主导航">
        <button v-for="item in menus" :key="item[0]" class="new-nav-item" :class="{ active: active === item[0] }" :aria-current="active === item[0] ? 'page' : undefined" @click="openView(item[0])">
          <el-icon aria-hidden="true"><component :is="item[2]" /></el-icon><span>{{ item[1] }}</span>
        </button>
      </nav>
      <div class="sidebar-bottom">
        <div class="sidebar-account">
          <button class="new-nav-item account-profile" :class="{ active: active === 'profile' }" @click="openView('profile')"><el-icon><User /></el-icon><span>{{ user?.realName || user?.username || '个人中心' }}</span></button>
        </div>
      </div>
    </aside>

    <div class="new-main">
      <main class="new-content">
        <div class="new-page-title">
          <h1>{{ pageTitle }}</h1>
          <div class="page-actions">
            <el-dropdown class="account-dropdown" popper-class="account-dropdown-popper">
              <button class="header-avatar" aria-label="账户头像菜单"><img v-if="avatarUrl" :src="avatarUrl" alt="" @error="handleAvatarError"/><el-icon v-else><UserFilled/></el-icon><span class="avatar-caret"><el-icon><ArrowDown/></el-icon></span></button>
              <template #dropdown><el-dropdown-menu><el-dropdown-item @click="openView('profile')">个人中心</el-dropdown-item><el-dropdown-item divided @click="logOut()">退出登录</el-dropdown-item></el-dropdown-menu></template>
            </el-dropdown>
          </div>
        </div>
        <div class="new-scroll" :class="{ 'is-assistant': active === 'assistant' }">
        <template v-if="active === 'overview'">
          <p v-if="loading" class="overview-loading-status" role="status" aria-live="polite">正在读取概览</p>
          <div v-if="overviewLoadError" class="overview-load-error" role="alert">{{ overviewLoadError }} <el-button link type="primary" @click="loadView">重试</el-button></div>
          <section class="overview-scope-toolbar" aria-label="概览范围筛选">
            <el-select v-model="summaryFilters.termId" clearable aria-label="按学期筛选概览" placeholder="全部学期"><el-option v-for="item in options.terms" :key="item.id" :label="item.name" :value="item.id"/></el-select>
            <el-select v-if="!isStudent" v-model="summaryFilters.classId" clearable aria-label="按班级筛选概览" placeholder="全部可见班级"><el-option v-for="item in options.classes" :key="item.id" :label="item.name" :value="item.id"/></el-select>
            <el-select v-if="!isStudent" v-model="summaryFilters.courseId" clearable aria-label="按课程筛选概览" placeholder="全部可见课程"><el-option v-for="item in options.courses" :key="item.id" :label="item.name" :value="item.id"/></el-select>
            <el-button :loading="loading" @click="loadView">刷新概览</el-button>
            <span v-if="summarySnapshot" class="overview-updated">{{ summarySnapshot.scopeLabel }} · 更新于 {{ new Date(summarySnapshot.generatedAt).toLocaleString() }}</span>
          </section>
          <section class="metrics-row" aria-label="成绩统计" v-loading="loading">
            <div class="metric"><span>成绩记录</span><strong>{{ analytics?.recordCount ?? '—' }}</strong></div>
            <div class="metric"><span>加权平均</span><strong>{{ analytics?.weightedAverage ?? '—' }}</strong></div>
            <div class="metric"><span>GPA</span><strong>{{ analytics?.gpa ?? '—' }}</strong></div>
            <div class="metric"><span>及格率</span><strong>{{ analytics?.passRate == null ? '—' : `${analytics.passRate}%` }}</strong></div>
          </section>
          <p v-if="Number(summarySnapshot?.metrics?.recordCount) === 0" class="overview-ai-summary-empty" role="status">暂无可用成绩，平均分、GPA 和及格率不计算。</p>
          <div class="overview-grid">
            <section class="overview-detail">
              <div class="detail-heading"><div><h2>成绩区间</h2><span>当前可见范围</span></div><el-icon class="detail-icon"><DataAnalysis /></el-icon></div>
              <OverviewChart kind="distribution" :distribution="analytics?.scoreDistribution || []" :loading="loading" aria-label="成绩区间占比饼图" empty-text="暂无成绩数据" />
            </section>
            <section class="overview-detail">
              <div class="detail-heading"><div><h2>课程概况</h2><span>按课程汇总</span></div><el-icon class="detail-icon"><Reading /></el-icon></div>
              <el-table :data="analytics?.courses || []" size="small" v-loading="loading" empty-text="暂无课程数据">
                <el-table-column prop="courseName" label="课程" min-width="160" show-overflow-tooltip />
                <el-table-column prop="averageScore" label="平均分" width="100" align="right" />
                <el-table-column prop="recordCount" label="记录数" width="100" align="right" />
              </el-table>
            </section>
          </div>
          <section class="overview-detail overview-term-trend" aria-label="学期趋势">
            <div class="detail-heading"><div><h2>学期趋势</h2><span>按学年与学期顺序排列</span></div><el-icon class="detail-icon"><TrendCharts /></el-icon></div>
            <OverviewChart kind="trend" :terms="analytics?.terms || []" :loading="loading" aria-label="学期趋势折线图" empty-text="暂无学期趋势" />
          </section>
        </template>

        <AssistantView v-if="active === 'assistant'" @logout="logOut($event, false, '登录已过期，请重新登录')" />

        <template v-if="active === 'foundation' && isAdmin">
          <div v-if="catalogLoadError" class="page-load-error catalog-load-error" role="alert">
            <span>{{ catalogLoadError }}</span><el-button link type="primary" :loading="loading" @click="loadView">重试</el-button>
          </div>
          <div v-if="loading" class="catalog-loading-state" role="status" aria-live="polite">正在读取教学资料…</div>
          <section class="foundation-actions-panel">
            <div class="panel-heading"><h2>新增教学资料</h2></div>
            <div class="foundation-actions-row">
              <div class="foundation-actions" aria-label="新增教学资料类型">
                <el-button v-for="[kind, label] in foundationActions" :key="kind" @click="openFoundationDialog(kind)">{{ label }}</el-button>
              </div>
            </div>
          </section>
          <section v-for="[kind, title, items] in [['departments', '学院目录', catalogRows.departments], ['classes', '班级目录', catalogRows.classes], ['courses', '课程目录', catalogRows.courses], ['terms', '学期目录', catalogRows.terms]]" :key="kind" class="table-panel foundation-directory">
            <div class="panel-heading"><h2>{{ title }}</h2><span>{{ catalogCountLabel(kind, items) }}</span></div>
            <div class="filter-toolbar catalog-table-filters">
              <el-input v-model="catalogFilters[kind].keyword" clearable :placeholder="catalogSearchPlaceholder(kind)" :aria-label="catalogSearchPlaceholder(kind)" @keyup.enter="searchCatalog(kind)" @clear="searchCatalog(kind)"/>
              <el-select v-if="kind === 'classes' || kind === 'courses'" v-model="catalogFilters[kind].departmentId" clearable placeholder="全部学院" :aria-label="`按学院筛选${catalogTitles[kind]}`" @change="searchCatalog(kind)"><el-option v-for="item in options.departments" :key="item.id" :label="item.name" :value="item.id"/></el-select>
              <el-input v-if="kind === 'classes'" v-model="catalogFilters.classes.entryYear" clearable placeholder="入学年份" aria-label="按入学年份筛选班级" @keyup.enter="searchCatalog('classes')" @clear="searchCatalog('classes')"/>
              <el-select v-if="kind === 'terms'" v-model="catalogFilters.terms.academicYear" clearable placeholder="全部学年" aria-label="按学年筛选学期" @change="searchCatalog('terms')"><el-option v-for="year in catalogAcademicYears" :key="year" :label="year" :value="year"/></el-select>
              <el-button @click="searchCatalog(kind)">筛选</el-button>
            </div>
            <div v-if="loading" class="catalog-directory-state">正在读取目录…</div>
            <div v-else-if="catalogLoadError" class="catalog-directory-state">目录暂时无法读取</div>
            <template v-else>
            <el-table :data="items" v-loading="loading" :empty-text="`暂无${catalogTitles[kind]}`" table-layout="fixed" stripe>
              <el-table-column prop="name" :label="`${catalogTitles[kind]}名称`" min-width="170" show-overflow-tooltip />
              <el-table-column prop="id" label="编号" width="110"/>
              <el-table-column v-if="kind === 'classes'" label="所属学院" min-width="150" show-overflow-tooltip><template #default="scope">{{ options.departments.find(item => String(item.id) === String(scope.row.department_id))?.name || '—' }}</template></el-table-column>
              <el-table-column v-if="kind === 'classes'" prop="entry_year" label="入学年份" width="110"/>
              <el-table-column v-if="kind === 'classes'" prop="student_count" label="学生人数" width="110"/>
              <el-table-column v-if="kind === 'courses'" label="所属学院" min-width="150" show-overflow-tooltip><template #default="scope">{{ options.departments.find(item => String(item.id) === String(scope.row.department_id))?.name || '—' }}</template></el-table-column>
              <el-table-column v-if="kind === 'courses'" prop="default_credits" label="默认学分" width="110"/>
              <el-table-column v-if="kind === 'terms'" prop="code" label="学期编码" min-width="140"/>
              <el-table-column v-if="kind === 'terms'" prop="academic_year" label="学年" width="120"/>
              <el-table-column v-if="kind === 'terms'" prop="term_order" label="学期顺序" width="100"/>
              <el-table-column label="操作" width="150" fixed="right"><template #default="scope"><el-button link type="primary" @click="openCatalogEditor(kind, scope.row)">详情 / 编辑</el-button><el-button link type="danger" @click="deleteCatalogItem(kind, scope.row)">删除</el-button></template></el-table-column>
            </el-table>
            <el-pagination v-if="catalogPaging[kind].total > catalogPaging[kind].pageSize" v-model:current-page="catalogPaging[kind].page" :page-size="catalogPaging[kind].pageSize" :total="catalogPaging[kind].total" layout="total, prev, pager, next" @current-change="page => changeCatalogPage(kind, page)"/>
            </template>
          </section>
        </template>

        <section v-if="active === 'accounts' && isAdmin" class="table-panel">
          <div v-if="pageLoadError" class="page-load-error" role="alert">
            <span>{{ pageLoadError }}</span><el-button link type="primary" :loading="loading" @click="loadView">重试</el-button>
          </div>
          <div v-if="loading" class="account-loading-state" role="status" aria-live="polite">正在读取账户…</div>
          <div class="panel-heading"><h2>账户目录</h2><div class="toolbar-actions"><span>{{ loading ? '正在读取…' : pageLoadError ? '账户数未知' : paging.total + ' 个账户' }}</span><el-button @click="openStudentAccountBatch">批量生成学生账户</el-button><el-button @click="downloadFile('/admin/accounts/import-template','accounts-import-template.xlsx')"><el-icon><Download/></el-icon>下载模板</el-button><el-button @click="downloadFile('/admin/accounts/export','accounts.xlsx',accountFilter)"><el-icon><Download/></el-icon>导出账户</el-button></div></div>
          <div class="filter-toolbar">
            <el-input v-model="accountFilter.keyword" clearable placeholder="搜索学号、工号、用户名或姓名" @keyup.enter="paging.page=1;loadView()" @clear="paging.page=1;loadView()" />
            <el-select v-model="accountFilter.role" clearable placeholder="全部角色" @change="paging.page=1;loadView()"><el-option label="管理员" value="ADMIN"/><el-option label="教师" value="TEACHER"/><el-option label="辅导员" value="COUNSELOR"/><el-option label="学生" value="STUDENT"/></el-select>
            <el-select v-model="accountFilter.status" clearable placeholder="全部状态" @change="paging.page=1;loadView()"><el-option label="启用" value="ACTIVE"/><el-option label="禁用" value="DISABLED"/></el-select>
          </div>
          <div class="account-table-scroll">
          <el-table :data="accountRows" v-loading="loading" stripe :empty-text="loading ? '正在读取账户' : pageLoadError ? '账户数据无法读取' : '没有匹配的账户'">
            <el-table-column prop="business_no" label="学号 / 工号" min-width="130" show-overflow-tooltip/><el-table-column prop="real_name" label="姓名" min-width="110" show-overflow-tooltip/><el-table-column prop="username" label="用户名" min-width="130" show-overflow-tooltip/><el-table-column prop="email" label="邮箱" min-width="170" show-overflow-tooltip/><el-table-column prop="phone" label="手机号" min-width="130" show-overflow-tooltip/><el-table-column label="角色" width="110"><template #default="scope">{{ roleLabels[scope.row.role] || scope.row.role }}</template></el-table-column><el-table-column prop="status" label="状态" width="100"/><el-table-column label="账户操作" min-width="190"><template #default="scope"><el-button link type="primary" @click="openAccountLifecycle(scope.row)">详情 / 编辑</el-button><el-button v-if="['TEACHER', 'COUNSELOR'].includes(scope.row.role)" link type="primary" @click="openScopeDialog(scope.row)">授权范围</el-button></template></el-table-column>
          </el-table>
          </div>
          <el-pagination v-if="paging.total > paging.pageSize" v-model:current-page="paging.page" :page-size="paging.pageSize" :total="paging.total" layout="total, prev, pager, next" @current-change="loadView" />
          <div class="file-row"><el-upload :auto-upload="false" :show-file-list="false" accept=".xlsx" :on-change="onFileChange"><el-button><el-icon><Upload/></el-icon>{{ forms.file?.name || '选择账户工作簿' }}</el-button></el-upload><el-input v-model="forms.temporaryPassword" type="password" show-password autocomplete="new-password" aria-label="新账户临时密码" placeholder="新账户临时密码"/><el-button type="primary" :disabled="!forms.file || !forms.temporaryPassword" :loading="fileState.uploading" @click="importFile">导入账户</el-button></div>
          <el-progress v-if="fileState.uploading" :percentage="fileState.progress" :show-text="false"/>
          <el-alert v-if="fileState.error" class="import-error" :title="fileState.error" type="error" :closable="false" show-icon role="alert" />
          <div v-if="fileState.report" class="import-result">共 {{ fileState.report.total }} 行 · 新增 {{ fileState.report.created }} · 跳过 {{ fileState.report.skipped }} · 失败 {{ fileState.report.failed }}</div>
        </section>

        <section v-if="active === 'students'" class="table-panel">
          <div v-if="pageLoadError" class="page-load-error" role="alert">
            <span>{{ pageLoadError }}</span><el-button link type="primary" :loading="loading" @click="loadView">重试</el-button>
          </div>
          <div v-if="loading" class="student-loading-state" role="status" aria-live="polite">正在读取学生…</div>
          <div class="panel-heading"><h2>{{ pageTitle }}</h2><span>{{ loading || pageLoadError ? '学生数量未知' : paging.total + ' 条记录' }}</span></div>
          <div class="filter-toolbar student-filters"><el-input v-model="studentFilter.keyword" clearable aria-label="搜索学生" placeholder="搜索学号或姓名" @keyup.enter="paging.page=1;loadView()"/><el-select v-model="studentFilter.classId" clearable aria-label="按班级筛选" placeholder="全部负责班级"><el-option v-for="item in options.classes" :key="item.id" :label="item.name" :value="item.id"/></el-select><el-button @click="paging.page=1;loadView()">筛选</el-button></div>
          <el-table :data="rows" v-loading="loading" stripe :empty-text="loading ? '正在读取学生' : pageLoadError ? '学生数据无法读取' : '当前范围内没有学生'">
            <el-table-column prop="student_no" label="学号" min-width="145"/><el-table-column prop="full_name" label="姓名" min-width="140"/><el-table-column prop="class_name" label="班级" min-width="180"/><el-table-column v-if="isAdmin" prop="major" label="专业" min-width="180"/>
            <el-table-column label="操作" :width="isAdmin ? 230 : 130" fixed="right"><template #default="scope"><el-button link type="primary" @click="openStudentDetail(scope.row)">成绩详情</el-button><el-button v-if="isAdmin" link type="primary" @click="openStudentAdmin(scope.row)">维护档案</el-button></template></el-table-column>
          </el-table>
          <el-pagination v-if="paging.total > paging.pageSize" v-model:current-page="paging.page" :page-size="paging.pageSize" :total="paging.total" layout="total, prev, pager, next" @current-change="loadView" />
        </section>

        <AdminStudentBatchPanel v-if="active === 'students' && isAdmin" :departments="options.departments" :classes="options.classes" @created="loadView" />

        <template v-if="active === 'grades'">
          <section v-if="canWriteGrades" id="grade-entry" class="entry-panel"><div class="panel-heading"><h2>{{ editingGrade ? '修改成绩' : '录入成绩' }}</h2><el-button v-if="editingGrade" text @click="cancelGradeEdit">取消修改</el-button></div>
            <p v-if="gradeFormError" id="grade-form-error" class="grade-form-error" role="alert">{{ gradeFormError }}</p>
            <div class="grade-form"><label>学生<el-select v-model="forms.grade.studentId" filterable remote :remote-method="searchStudents" placeholder="搜索并选择学生" :aria-describedby="gradeFormError ? 'grade-form-error' : undefined"><el-option v-for="item in options.students" :key="item.id" :label="`${item.student_no} · ${item.full_name}`" :value="item.id"/></el-select></label><label>课程<el-select v-model="forms.grade.courseId" placeholder="选择课程" :aria-describedby="gradeFormError ? 'grade-form-error' : undefined"><el-option v-for="item in options.courses" :key="item.id" :label="item.name" :value="item.id"/></el-select></label><label>学期<el-select v-model="forms.grade.termId" placeholder="选择学期" :aria-describedby="gradeFormError ? 'grade-form-error' : undefined"><el-option v-for="item in options.terms" :key="item.id" :label="item.name" :value="item.id"/></el-select></label><label>考核类型<el-select v-model="forms.grade.assessmentType"><el-option label="考试" value="EXAM"/><el-option label="考查" value="ASSESSMENT"/></el-select></label><label>成绩<el-input-number v-model="forms.grade.score" :min="0" :max="100" :precision="2" :aria-describedby="gradeFormError ? 'grade-form-error' : undefined"/></label><label>学分快照<el-input-number v-model="forms.grade.credits" :min="0" :max="999.99" :precision="2" :aria-describedby="gradeFormError ? 'grade-form-error' : undefined"/></label><el-button type="primary" @click="addGrade">{{ editingGrade ? '保存修改' : '保存成绩' }}</el-button></div>
            <div class="grade-import-section">
              <div class="panel-heading"><h2>批量导入</h2><div class="toolbar-actions"><el-button @click="downloadFile('/grades/import-template', 'grades-import-template.xlsx')"><el-icon><Download /></el-icon>模板</el-button><el-button @click="downloadFile('/grades/export', 'grades.xlsx', filters)"><el-icon><Download /></el-icon>导出结果</el-button></div></div>
              <div class="file-row"><el-upload :auto-upload="false" :show-file-list="false" accept=".xlsx" :on-change="onFileChange"><el-button><el-icon><Upload /></el-icon>{{ forms.file?.name || '选择成绩工作簿' }}</el-button></el-upload><el-button type="primary" :disabled="!forms.file" :loading="fileState.uploading" @click="importFile">导入成绩</el-button></div>
              <el-progress v-if="fileState.uploading" :percentage="fileState.progress" :show-text="false" />
              <el-alert v-if="fileState.error" class="import-error" :title="fileState.error" type="error" :closable="false" show-icon role="alert" />
              <div v-if="fileState.report" class="import-result">已处理 {{ fileState.report.total }} 行 · 新增 {{ fileState.report.created }} · 跳过 {{ fileState.report.skipped }} · 失败 {{ fileState.report.failed }}</div>
            </div>
          </section>
          <section class="table-panel">
            <div v-if="pageLoadError" class="page-load-error" role="alert">
              <span>{{ pageLoadError }}</span><el-button link type="primary" :loading="loading" @click="loadView">重试</el-button>
            </div>
            <div v-if="loading" class="grade-loading-state" role="status" aria-live="polite">正在读取成绩…</div>
            <div class="panel-heading"><h2>{{ isStudent ? '我的成绩' : '成绩记录' }}</h2><span>{{ pageLoadError ? '记录数未知' : loading ? '正在读取…' : paging.total + ' 条记录' }}</span></div>
            <div v-if="isStudent" class="student-summary-list" v-loading="loading">
              <article v-for="summary in mySummaries" :key="summary.termId" class="student-summary-row">
                <strong>{{ termLabel(summary.termId) }}</strong>
                <span>加权平均 <b>{{ summary.weightedAverage ?? '—' }}</b></span>
                <span>GPA <b>{{ summary.gpa ?? '—' }}</b></span>
                <span>已修学分 <b>{{ summary.totalCredits ?? '—' }}</b></span>
                <span>班级排名 <b>{{ summary.classRank ?? '—' }}</b></span>
              </article>
            </div>
            <div class="filter-toolbar grade-filters"><el-input v-if="!isStudent" v-model="filters.keyword" clearable aria-label="搜索成绩" placeholder="搜索学号、姓名或课程" @keyup.enter="paging.page=1;loadView()"/><el-select v-model="filters.termId" clearable aria-label="按学期筛选" placeholder="全部学期"><el-option v-for="item in options.terms" :key="item.id" :label="item.name" :value="item.id"/></el-select><el-select v-model="filters.courseId" v-if="!isStudent" clearable aria-label="按课程筛选" placeholder="全部课程"><el-option v-for="item in options.courses" :key="item.id" :label="item.name" :value="item.id"/></el-select><el-select v-model="filters.classId" v-if="!isStudent" clearable aria-label="按班级筛选" placeholder="全部负责班级"><el-option v-for="item in options.classes" :key="item.id" :label="item.name" :value="item.id"/></el-select><el-input v-if="!isStudent" v-model="filters.scoreMin" aria-label="最低分" type="number" placeholder="最低分"/><el-input v-if="!isStudent" v-model="filters.scoreMax" aria-label="最高分" type="number" placeholder="最高分"/><el-button @click="paging.page=1;loadView()">筛选</el-button></div>
            <el-table class="grade-record-table" :data="rows" v-loading="loading" stripe :empty-text="loading ? '正在读取成绩' : pageLoadError ? '成绩数据无法读取' : '当前筛选条件下没有成绩'">
              <el-table-column prop="student_no" label="学号" min-width="120" show-overflow-tooltip v-if="!isStudent"/><el-table-column prop="full_name" label="学生" min-width="110" show-overflow-tooltip v-if="!isStudent"/><el-table-column prop="course_name" label="课程" min-width="135" show-overflow-tooltip/><el-table-column prop="term_name" label="学期" min-width="140" show-overflow-tooltip/><el-table-column prop="credits_snapshot" label="学分" width="75" align="right"/><el-table-column prop="assessment_type" label="考核" width="75"><template #default="scope">{{ scope.row.assessment_type === 'EXAM' ? '考试' : '考查' }}</template></el-table-column><el-table-column prop="score_value" label="成绩" width="90" align="right"/><el-table-column prop="grade_point" label="GPA" width="75" align="right"/>
              <el-table-column v-if="canWriteGrades" label="操作" width="110" fixed="right"><template #default="scope"><el-button link type="primary" :icon="Edit" aria-label="修改成绩" @click="editGrade(scope.row)"/><el-button link type="danger" :icon="Delete" aria-label="删除成绩" @click="deleteGrade(scope.row)"/></template></el-table-column>
            </el-table>
            <el-pagination v-if="paging.total > paging.pageSize" v-model:current-page="paging.page" :page-size="paging.pageSize" :total="paging.total" layout="total, prev, pager, next" @current-change="loadView" />
          </section>
          <GradeBatchPanel v-if="canWriteGrades" :courses="options.courses" :terms="options.terms" :student-search-path="isAdmin ? '/admin/students' : '/students'" :busy="loading" @saved="loadView" />
        </template>

        <section v-if="active === 'operations' && isAdmin" class="table-panel audit-panel">
          <div v-if="pageLoadError" class="page-load-error" role="alert">
            <span>{{ pageLoadError }}</span><el-button link type="primary" :loading="loading" @click="loadView">重试</el-button>
          </div>
          <div v-if="loading" class="audit-loading-state" role="status" aria-live="polite">正在读取操作记录…</div>
          <div class="panel-heading">
            <h2>操作记录</h2>
            <div class="toolbar-actions">
              <span>{{ loading ? '正在读取…' : pageLoadError ? '记录数未知' : filteredAuditRows.length + ' 条记录' }}</span>
              <el-button :loading="loading" @click="loadView">刷新</el-button>
            </div>
          </div>
          <div class="filter-toolbar audit-filter-toolbar">
            <el-input v-model="auditFilters.keyword" clearable aria-label="搜索操作记录" placeholder="搜索操作者、操作、目标、错误码或追踪号" />
            <el-select v-model="auditFilters.outcome" clearable aria-label="按操作结果筛选" placeholder="全部结果">
              <el-option label="成功" value="SUCCESS"/>
              <el-option label="失败" value="FAILURE"/>
            </el-select>
            <el-select v-model="auditFilters.role" clearable aria-label="按操作者角色筛选" placeholder="全部角色">
              <el-option label="管理员" value="ADMIN"/>
              <el-option label="教师" value="TEACHER"/>
              <el-option label="辅导员" value="COUNSELOR"/>
              <el-option label="学生" value="STUDENT"/>
            </el-select>
          </div>
          <div class="account-table-scroll">
            <el-table :data="pagedAuditRows" v-loading="loading" stripe :empty-text="loading ? '正在读取操作记录' : pageLoadError ? '操作记录无法读取' : auditRows.length ? '当前筛选条件下没有操作记录' : '暂无操作记录'">
              <el-table-column label="时间" width="170">
                <template #default="{ row }"><span class="audit-time">{{ formatAuditTime(row.created_at) }}</span></template>
              </el-table-column>
              <el-table-column label="操作者" min-width="155">
                <template #default="{ row }">
                  <div class="audit-actor-cell">
                    <strong>{{ row.actor_name || '未识别操作者' }}</strong>
                    <span>{{ auditRoleLabel(row.role) }}<template v-if="row.actor_id !== null && row.actor_id !== undefined"> · #{{ row.actor_id }}</template></span>
                  </div>
                </template>
              </el-table-column>
              <el-table-column label="操作" min-width="185">
                <template #default="{ row }">
                  <div class="audit-action-cell">
                    <strong>{{ auditActionLabel(row.action) }}</strong>
                    <span>{{ row.action }}</span>
                  </div>
                </template>
              </el-table-column>
              <el-table-column label="目标" min-width="170" show-overflow-tooltip>
                <template #default="{ row }">{{ auditTargetLabel(row.target_type, row.target_id) }}</template>
              </el-table-column>
              <el-table-column label="结果" width="145">
                <template #default="{ row }">
                  <div class="audit-result-cell">
                    <el-tag :type="row.outcome === 'SUCCESS' ? 'success' : 'danger'" size="small" effect="light">{{ auditOutcomeLabel(row.outcome) }}</el-tag>
                    <span v-if="row.error_code" class="audit-error-code">{{ row.error_code }}</span>
                  </div>
                </template>
              </el-table-column>
              <el-table-column label="追踪号" min-width="210" show-overflow-tooltip>
                <template #default="{ row }"><span class="audit-trace">{{ row.trace_id || '—' }}</span></template>
              </el-table-column>
            </el-table>
          </div>
          <el-pagination v-if="filteredAuditRows.length > auditPaging.pageSize" v-model:current-page="auditPaging.page" :page-size="auditPaging.pageSize" :total="filteredAuditRows.length" layout="total, prev, pager, next" />
          <p class="audit-note">按时间倒序显示最近最多 500 条操作记录；仅展示脱敏后的操作元数据，不包含密码、令牌或请求体。</p>
        </section>

        <section v-if="active === 'profile'" class="profile-layout">
          <div v-if="pageLoadError" class="page-load-error" role="alert">
            <span>{{ pageLoadError }}</span><el-button link type="primary" :loading="loading" @click="loadView">重试</el-button>
          </div>
          <div v-if="loading" class="profile-loading-state" role="status" aria-live="polite">正在读取个人资料…</div>
          <section class="profile-panel"><div class="panel-heading"><h2>个人资料</h2><el-upload :auto-upload="false" :show-file-list="false" accept="image/jpeg,image/png,image/gif,image/webp" :on-change="updateAvatar"><el-button type="primary">更换头像</el-button></el-upload></div>
            <div class="profile-identity"><img v-if="avatarUrl" :src="avatarUrl" alt="当前头像" @error="handleAvatarError"/><span v-else class="user-avatar large"><el-icon><UserFilled/></el-icon></span><div><strong>{{ profile.realName }}</strong><span>{{ profile.username }}</span></div><el-button v-if="profile.avatarUrl" class="profile-avatar-remove" text @click="removeAvatar">移除头像</el-button></div>
            <div class="profile-fields"><label>用户名<el-input v-model="profile.username" aria-label="用户名" maxlength="30"/></label><div class="field-actions"><el-button @click="checkAvailability('username', profile.username)">检查占用</el-button><span v-if="availability.username !== null">{{ availability.username ? '可用' : '已占用' }}</span><el-button type="primary" @click="changeUsername">更新用户名</el-button></div><label>邮箱<el-input v-model="contacts.email" aria-label="邮箱" type="email"/></label><label>手机号<el-input v-model="contacts.phone" aria-label="手机号" maxlength="11"/></label><div class="field-actions"><el-button @click="checkAvailability('email', contacts.email)">检查邮箱</el-button><el-button @click="checkAvailability('phone', contacts.phone)">检查手机号</el-button><el-button type="primary" @click="saveContacts">保存联系方式</el-button></div></div>
          </section>
          <section class="profile-panel"><div class="panel-heading"><h2>密码与登录</h2></div><div class="password-fields"><label>当前密码<el-input v-model="password.current" aria-label="当前密码" type="password" show-password autocomplete="current-password" @input="password.verified=false"/></label><el-button :disabled="!password.current" @click="verifyPassword">验证密码</el-button><label>新密码<el-input v-model="password.next" aria-label="新密码" type="password" show-password autocomplete="new-password"/></label><el-button type="primary" :disabled="!password.verified || !password.next" @click="changePassword">更新密码</el-button></div></section>
        </section>
        </div>
      </main>

      <el-dialog v-model="accountLifecycle.visible" title="账户详情与维护" width="min(720px, calc(100vw - 32px))" append-to-body :close-on-click-modal="false" class="workspace-dialog account-lifecycle-dialog" @closed="accountLifecycle.account = null">
        <AdminAccountLifecyclePanel
          v-if="accountLifecycle.account"
          :account="accountLifecycle.account"
          :busy="accountLifecycle.busy"
          :allow-delete="String(accountLifecycle.account.id) !== String(user.id)"
          @edit="saveAdminAccountProfile"
          @remove="removeAdminAccount"
          @change-role="changeAdminAccountRole"
          @change-status="changeAdminAccountStatus"
          @reset-password="resetAdminAccountPassword"
        />
      </el-dialog>
      <el-dialog v-model="studentAccountBatch.visible" title="批量生成学生账户" width="min(620px, calc(100vw - 32px))" append-to-body :close-on-click-modal="false" :close-on-press-escape="!studentAccountBatch.saving" class="workspace-dialog student-account-batch-dialog" @opened="focusStudentAccountBatchMode" @closed="studentAccountBatch.temporaryPassword = ''; studentBatchSearchId++">
        <div class="student-account-batch-content">
          <p class="student-admin-note">系统使用学生学号作为账户业务号和初始用户名。所有新账户都会要求首次登录后修改临时密码；任一档案或标识校验失败时，本批不会创建部分账户。</p>
          <fieldset class="student-account-batch-mode">
            <legend>生成范围</legend>
            <label><input v-model="studentAccountBatch.mode" type="radio" value="all"/>全部当前未绑定账户的学生</label>
            <label><input v-model="studentAccountBatch.mode" type="radio" value="selected"/>指定学生档案</label>
          </fieldset>
          <div v-if="studentAccountBatch.mode === 'selected'" class="student-account-batch-picker">
            <el-input v-model="studentAccountBatch.keyword" clearable placeholder="按学号或姓名搜索学生" aria-label="搜索待生成账户的学生" @keyup.enter="searchBatchStudents()" @clear="searchBatchStudents('')"/>
            <el-button :loading="studentAccountBatch.loading" @click="searchBatchStudents()">搜索</el-button>
            <el-checkbox-group v-model="studentAccountBatch.selectedIds" v-loading="studentAccountBatch.loading" class="student-account-batch-list">
              <el-checkbox v-for="student in studentAccountBatch.students" :key="student.id" :value="String(student.id)">{{ student.student_no }} · {{ student.full_name }} · {{ student.class_name || '未分班' }}</el-checkbox>
              <p v-if="!studentAccountBatch.loading && !studentAccountBatch.students.length" class="student-admin-note">没有匹配的学生档案</p>
            </el-checkbox-group>
            <p class="student-admin-note">已选择 {{ studentAccountBatch.selectedIds.length }} 人；每批最多 1000 人。</p>
          </div>
          <label class="student-account-batch-password">临时密码<el-input v-model="studentAccountBatch.temporaryPassword" type="password" show-password autocomplete="new-password" maxlength="20" aria-label="生成账户的临时密码" /></label>
          <p v-if="studentAccountBatch.report" class="student-account-batch-summary" role="status" aria-live="polite">共 {{ studentAccountBatch.report.total }} 人 · 新增 {{ studentAccountBatch.report.created }} · 跳过 {{ studentAccountBatch.report.skipped }} · 失败 {{ studentAccountBatch.report.failed }}</p>
          <ul v-if="studentAccountBatch.report?.rows?.length" class="student-account-batch-results" aria-label="学生账户生成结果">
            <li v-for="row in studentAccountBatch.report.rows" :key="`${row.studentId}-${row.code}`"><span>{{ row.studentId }}</span><strong>{{ row.code }}</strong><span>{{ row.message }}</span></li>
          </ul>
        </div>
        <template #footer><el-button :disabled="studentAccountBatch.saving" @click="studentAccountBatch.visible = false">关闭</el-button><el-button type="primary" :loading="studentAccountBatch.saving" :disabled="!studentAccountBatch.temporaryPassword" @click="generateStudentAccounts">生成账户</el-button></template>
      </el-dialog>
      <el-dialog v-model="foundationDialog.visible" :title="foundationDialogTitle" width="520px" append-to-body :close-on-click-modal="false" class="workspace-dialog foundation-dialog" @closed="clearFoundationPassword">
        <div class="dialog-fields">
          <label v-if="foundationDialog.kind === 'department'">学院名称<el-input v-model="forms.foundation.department" placeholder="例如：信息工程学院"/></label>

          <template v-if="foundationDialog.kind === 'class'">
            <label>班级名称<el-input v-model="forms.foundation.className" placeholder="班级名称"/></label>
            <label>所属学院<el-select v-model="forms.foundation.departmentId" placeholder="选择学院"><el-option v-for="item in options.departments" :key="item.id" :label="item.name" :value="item.id"/></el-select></label>
            <label>入学年份<el-input-number v-model="forms.foundation.entryYear" :min="2000" :max="2100"/></label>
          </template>

          <template v-if="foundationDialog.kind === 'term'">
            <label>学期编码<el-input v-model="forms.foundation.termCode" placeholder="如 2026-FALL"/></label>
            <label>学期名称<el-input v-model="forms.foundation.termName" placeholder="学期名称"/></label>
            <label>学年<el-input v-model="forms.foundation.academicYear" placeholder="2026-2027"/></label>
            <label>学期顺序<el-input-number v-model="forms.foundation.termOrder" :min="1" :max="3"/></label>
          </template>

          <template v-if="foundationDialog.kind === 'course'">
            <label>课程名称<el-input v-model="forms.foundation.courseName" placeholder="课程名称"/></label>
            <label>所属学院<el-select v-model="forms.foundation.departmentId" placeholder="选择学院"><el-option v-for="item in options.departments" :key="item.id" :label="item.name" :value="item.id"/></el-select></label>
            <label>默认学分<el-input-number v-model="forms.foundation.credits" :min="0" :precision="2"/></label>
          </template>

          <template v-if="foundationDialog.kind === 'student'">
            <label>学号<el-input v-model="forms.student.studentNo" placeholder="学号"/></label>
            <label>学生姓名<el-input v-model="forms.student.fullName" placeholder="姓名"/></label>
            <label>专业<el-input v-model="forms.student.major" placeholder="专业"/></label>
            <label>档案学院<el-select v-model="forms.student.departmentId" placeholder="选择学院"><el-option v-for="item in options.departments" :key="item.id" :label="item.name" :value="item.id"/></el-select></label>
            <label>档案班级<el-select v-model="forms.student.classId" placeholder="选择班级"><el-option v-for="item in options.classes" :key="item.id" :label="item.name" :value="item.id"/></el-select></label>
          </template>

          <template v-if="foundationDialog.kind === 'staff'">
            <label>账户业务号<el-input v-model="forms.account.businessNo" placeholder="工号"/></label>
            <label>账户用户名<el-input v-model="forms.account.username" placeholder="用户名"/></label>
            <label>姓名<el-input v-model="forms.account.realName" placeholder="姓名"/></label>
            <label>账户类型<el-select v-model="forms.account.role"><el-option label="教师" value="TEACHER"/><el-option label="辅导员" value="COUNSELOR"/></el-select></label>
            <label>初始密码<el-input v-model="forms.account.password" type="password" show-password autocomplete="new-password"/></label>
          </template>
        </div>
        <template #footer><el-button @click="foundationDialog.visible = false">取消</el-button><el-button type="primary" @click="submitFoundationDialog">保存</el-button></template>
      </el-dialog>

      <el-dialog v-model="catalogEditor.visible" :title="`${catalogTitles[catalogEditor.kind] || '教学资料'}详情与维护`" width="min(620px, calc(100vw - 32px))" append-to-body :close-on-click-modal="false" class="workspace-dialog catalog-editor-dialog">
        <div v-loading="catalogEditor.busy" class="dialog-fields">
          <p v-if="catalogEditor.item" class="student-detail-identity">编号 {{ catalogEditor.item.id }}<template v-if="catalogEditor.kind === 'terms'"> · 编码 {{ catalogEditor.item.code }}（创建后不可修改）</template><template v-if="catalogEditor.kind === 'classes'"> · 当前学生 {{ catalogEditor.item.student_count ?? 0 }} 人</template></p>
          <label>{{ catalogTitles[catalogEditor.kind] || '资料' }}名称<el-input v-model="catalogEditor.draft.name" maxlength="120" :disabled="catalogEditor.busy"/></label>
          <template v-if="catalogEditor.kind === 'classes'">
            <label>所属学院<el-select v-model="catalogEditor.draft.departmentId" :disabled="catalogEditor.busy"><el-option v-for="item in options.departments" :key="item.id" :label="item.name" :value="item.id"/></el-select></label>
            <label>入学年份<el-input-number v-model="catalogEditor.draft.entryYear" :min="1900" :max="2200" :disabled="catalogEditor.busy"/></label>
          </template>
          <template v-if="catalogEditor.kind === 'courses'">
            <label>所属学院<el-select v-model="catalogEditor.draft.departmentId" :disabled="catalogEditor.busy"><el-option v-for="item in options.departments" :key="item.id" :label="item.name" :value="item.id"/></el-select></label>
            <label>默认学分<el-input-number v-model="catalogEditor.draft.defaultCredits" :min="0" :max="999.99" :precision="2" :step="0.5" :disabled="catalogEditor.busy"/></label>
          </template>
          <template v-if="catalogEditor.kind === 'terms'"><label>学年<el-input v-model="catalogEditor.draft.academicYear" placeholder="YYYY-YYYY" :disabled="catalogEditor.busy"/></label><label>学期顺序<el-input-number v-model="catalogEditor.draft.termOrder" :min="1" :max="3" :disabled="catalogEditor.busy"/></label></template>
        </div>
        <template #footer><el-button :disabled="catalogEditor.busy" @click="catalogEditor.visible = false">取消</el-button><el-button type="primary" :loading="catalogEditor.busy" :disabled="!catalogEditor.item" @click="saveCatalogEdit">保存修改</el-button></template>
      </el-dialog>

      <el-dialog v-model="studentDetail.visible" :title="studentDetail.student ? `${studentDetail.student.full_name} · 成绩详情` : '成绩详情'" width="min(960px, calc(100vw - 32px))" append-to-body class="workspace-dialog student-detail-dialog" @closed="studentDetailRequestId++; studentDetail.loading = false">
        <div v-loading="studentDetail.loading" class="student-detail-content">
          <p v-if="studentDetail.student" class="student-detail-identity">{{ studentDetail.student.student_no }} · {{ studentDetail.student.class_name }}</p>
          <section class="student-detail-section">
            <h3>学期汇总</h3>
            <el-table :data="studentDetail.summaries" size="small" empty-text="暂无成绩汇总">
              <el-table-column label="学期" min-width="140"><template #default="scope">{{ termLabel(scope.row.termId) }}</template></el-table-column>
              <el-table-column prop="recordCount" label="课程数" width="90" align="right"/>
              <el-table-column prop="arithmeticAverage" label="算术平均" width="110" align="right"/>
              <el-table-column prop="weightedAverage" label="加权平均" width="110" align="right"/>
              <el-table-column prop="gpa" label="GPA" width="90" align="right"/>
              <el-table-column prop="classRank" label="班级排名" width="100" align="right"/>
            </el-table>
          </section>
          <section class="student-detail-section">
            <h3>成绩记录</h3>
            <el-table :data="studentDetail.records" size="small" max-height="360" empty-text="暂无成绩记录">
              <el-table-column prop="course_name" label="课程" min-width="160"/>
              <el-table-column prop="term_name" label="学期" min-width="150"/>
              <el-table-column prop="credits_snapshot" label="学分" width="90" align="right"/>
              <el-table-column prop="score_value" label="成绩" width="90" align="right"/>
              <el-table-column prop="grade_point" label="GPA" width="80" align="right"/>
            </el-table>
          </section>
        </div>
      </el-dialog>

      <el-dialog v-model="studentAdminDialog.visible" :title="studentAdminDialog.student ? `${studentAdminDialog.student.student_no} · 档案维护` : '学生档案维护'" width="min(760px, calc(100vw - 32px))" append-to-body :close-on-click-modal="false" class="workspace-dialog student-admin-dialog" @closed="studentAdminRequestId++; studentAccountSearchId++">
        <div v-if="studentAdminDialog.student" v-loading="studentAdminLoading" class="student-admin-content">
          <section class="student-admin-section">
            <h3>学生资料</h3>
            <div class="student-admin-fields">
              <label>学号<el-input v-model="studentAdminDraft.studentNo" maxlength="32" autocomplete="off" /></label>
              <label>姓名<el-input v-model="studentAdminDraft.fullName" maxlength="80" autocomplete="name" /></label>
              <label>性别<el-select v-model="studentAdminDraft.gender" clearable placeholder="未填写"><el-option label="男" value="MALE"/><el-option label="女" value="FEMALE"/><el-option label="其他" value="OTHER"/></el-select></label>
              <label>专业<el-input v-model="studentAdminDraft.major" maxlength="120" /></label>
              <label>学院<el-select v-model="studentAdminDraft.departmentId" placeholder="选择学院"><el-option v-for="item in options.departments" :key="item.id" :label="item.name" :value="String(item.id)"/></el-select></label>
              <label>班级<el-select v-model="studentAdminDraft.classId" placeholder="选择班级"><el-option v-for="item in options.classes.filter(entry => String(entry.department_id) === String(studentAdminDraft.departmentId))" :key="item.id" :label="item.name" :value="String(item.id)"/></el-select></label>
            </div>
            <p v-if="studentAdminError" class="student-admin-error" role="alert">{{ studentAdminError }}</p>
            <div class="student-admin-actions"><el-button type="primary" :loading="studentAdminDialog.saving" :disabled="studentAdminDialog.saving" @click="saveStudentAdminProfile">保存资料</el-button></div>
          </section>
          <section class="student-admin-section">
            <div class="student-admin-section-heading"><h3>学生账户绑定</h3><span>{{ studentAdminDialog.student.account_id ? '已绑定' : '未绑定' }}</span></div>
            <label>学生账户<el-select v-model="studentAdminDraft.accountId" clearable filterable remote :remote-method="searchStudentAccountCandidates" :loading="studentAccountCandidatesLoading" placeholder="搜索未绑定的学生账户"><el-option v-for="account in bindableStudentAccounts" :key="account.id" :label="`${account.business_no || account.username} · ${account.real_name} · ${account.status}`" :value="String(account.id)"/></el-select></label>
            <p class="student-admin-note">更换绑定会解除当前账户关联；账户登录标识和密码不变。</p>
            <div class="student-admin-actions"><el-button :loading="studentAdminDialog.binding" :disabled="studentAdminDialog.binding || studentAccountCandidatesLoading || String(studentAdminDraft.accountId) === String(studentAdminDialog.student.account_id || '')" @click="saveStudentAccountBinding">{{ studentAdminDraft.accountId ? '保存绑定' : '解除绑定' }}</el-button></div>
          </section>
          <section class="student-admin-danger">
            <div><h3>删除档案</h3><p>已有成绩或账户绑定时，服务端会拒绝删除并保留档案。</p></div>
            <el-button type="danger" plain @click="deleteStudentProfile">删除档案</el-button>
          </section>
        </div>
      </el-dialog>

      <el-dialog v-model="scopeDialog.visible" :title="scopeDialog.account ? `${scopeDialog.account.real_name} · 授权范围` : '授权范围'" width="min(760px, calc(100vw - 32px))" append-to-body class="workspace-dialog scope-dialog" @closed="closeScopeDialog">
        <div v-loading="scopeDialog.loading" class="scope-dialog-content">
          <section v-if="scopeDialog.account?.role === 'TEACHER'" class="scope-section">
            <div class="scope-section-heading"><div><h3>授权课程</h3><span>{{ scopeDialog.courseIds.length }} 门</span></div><el-button type="primary" :disabled="!scopeDialog.loaded || Boolean(scopeDialog.savingType)" :loading="scopeDialog.savingType === 'course'" @click="saveAccountScope('course')">保存课程授权</el-button></div>
            <el-checkbox-group v-model="scopeDialog.courseIds" class="scope-check-list">
              <el-checkbox v-for="course in options.courses" :key="course.id" :value="String(course.id)">{{ course.name }} · {{ course.default_credits }} 学分</el-checkbox>
            </el-checkbox-group>
            <p v-if="!options.courses.length" class="scope-empty">当前没有可分配课程</p>
          </section>
          <section v-if="['TEACHER', 'COUNSELOR'].includes(scopeDialog.account?.role)" class="scope-section">
            <div class="scope-section-heading"><div><h3>{{ scopeDialog.account?.role === 'TEACHER' ? '授权班级' : '负责班级' }}</h3><span>{{ scopeDialog.classIds.length }} 个</span></div><el-button type="primary" :disabled="!scopeDialog.loaded || Boolean(scopeDialog.savingType)" :loading="scopeDialog.savingType === 'class'" @click="saveAccountScope('class')">保存班级授权</el-button></div>
            <el-checkbox-group v-model="scopeDialog.classIds" class="scope-check-list">
              <el-checkbox v-for="item in options.classes" :key="item.id" :value="String(item.id)">{{ item.name }} · {{ item.entry_year }} 级</el-checkbox>
            </el-checkbox-group>
            <p v-if="!options.classes.length" class="scope-empty">当前没有可分配班级</p>
          </section>
        </div>
      </el-dialog>

    </div>

    <div class="toast-stack" aria-live="assertive" aria-relevant="additions text">
      <TransitionGroup name="toast">
        <div v-for="(notice, index) in notices" :key="notice.id" class="toast-card" :class="`toast-${notice.type}`" :role="notice.type === 'error' ? 'alert' : 'status'" :style="{ '--toast-index': Math.min(index, 4) }">
          <el-icon aria-hidden="true"><component :is="noticeIcons[notice.type]"/></el-icon>
          <span>{{ notice.message }}</span>
        </div>
      </TransitionGroup>
    </div>
  </div>
</template>

<style src="./role-workspace.css"></style>
