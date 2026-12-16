const ACTION_LABELS = {
  AUTH_LOGIN: '登录',
  AUTH_LOGOUT: '退出登录',
  ADMIN_BOOTSTRAP: '初始化管理员',
  ADMIN_PASSWORD_RECOVERY: '恢复管理员密码',
  PROFILE_USERNAME_CHANGE: '修改用户名',
  PROFILE_CONTACT_CHANGE: '修改联系方式',
  PROFILE_PASSWORD_CHANGE: '修改密码',
  ACCOUNT_ROLE_CHANGE: '修改账户角色',
  ACCOUNT_STATUS_CHANGE: '修改账户状态',
  ACCOUNT_PASSWORD_RESET: '重置账户密码',
  ACCOUNT_PROFILE_UPDATE: '修改账户资料',
  ACCOUNT_DELETE: '删除账户',
  ACCOUNT_IMPORT: '导入账户',
  ACCOUNT_EXPORT: '导出账户',
  AVATAR_REPLACE: '更换头像',
  AVATAR_REMOVE: '移除头像',
  DOMAIN_CREATE: '新增基础资料',
  DOMAIN_UPDATE: '修改基础资料',
  DOMAIN_DELETE: '删除基础资料',
  STUDENT_BATCH_CREATE: '批量新增学生档案',
  STUDENT_UPDATE: '修改学生档案',
  STUDENT_DELETE: '删除学生档案',
  STUDENT_ACCOUNT_BINDING: '绑定或解绑学生账户',
  STUDENT_ACCOUNT_GENERATE: '批量生成学生账户',
  GRADE_CREATE: '新增成绩',
  GRADE_BATCH_CREATE: '批量新增成绩',
  GRADE_UPDATE: '修改成绩',
  GRADE_DELETE: '删除成绩',
  GRADE_IMPORT: '导入成绩',
  GRADE_EXPORT: '导出成绩',
  SCOPE_ASSIGN: '新增授权',
  SCOPE_REPLACE: '替换授权',
  DERIVED_DATA_REBUILD: '重建派生数据',
  AI_WRITE_DRAFT_PREPARE: '准备 AI 变更草稿',
  AI_WRITE_DRAFT_DETAILS: '补充 AI 变更草稿',
  AI_WRITE_CONFIRM: '确认 AI 变更',
  AI_WRITE_EXECUTE: '执行 AI 变更',
}

const TARGET_LABELS = {
  account: '账户',
  student: '学生档案',
  grade: '成绩',
  grade_batch: '成绩批次',
  catalog: '教学资料',
  domain: '基础资料',
  ai_write_draft: 'AI 变更草稿',
  student_batch: '学生档案批次',
  student_account_batch: '学生账户批次',
  account_import: '账户导入',
  account_export: '账户导出',
  grade_export: '成绩导出',
  system: '系统',
}

const DOMAIN_KIND_LABELS = {
  accounts: '账户',
  students: '学生档案',
  departments: '学院',
  classes: '班级',
  courses: '课程',
  terms: '学期',
  scopes: '授权关系',
}

const ROLE_LABELS = { ADMIN: '管理员', TEACHER: '教师', COUNSELOR: '辅导员', STUDENT: '学生' }
const OUTCOME_LABELS = { SUCCESS: '成功', FAILURE: '失败' }

export function auditActionLabel(code) {
  return ACTION_LABELS[code] || code || '—'
}

export function auditTargetLabel(type, targetId) {
  const id = targetId === null || targetId === undefined ? '' : String(targetId)
  if (type === 'domain') return DOMAIN_KIND_LABELS[id] || id || TARGET_LABELS[type] || '—'
  const label = TARGET_LABELS[type] || type || '—'
  return id ? `${label} #${id}` : label
}

export function auditRoleLabel(role) {
  return ROLE_LABELS[role] || role || '—'
}

export function auditOutcomeLabel(outcome) {
  return OUTCOME_LABELS[outcome] || outcome || '—'
}

export function formatAuditTime(value) {
  if (value === null || value === undefined || value === '') return '—'
  const text = value instanceof Date ? value.toISOString() : String(value)
  const hasZone = /(?:Z|[+-]\d{2}:?\d{2})$/i.test(text)
  const date = value instanceof Date ? value : new Date(hasZone ? text : `${text}+08:00`)
  if (Number.isNaN(date.getTime())) return text
  const parts = Object.fromEntries(new Intl.DateTimeFormat('zh-CN', {
    timeZone: 'Asia/Shanghai',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hourCycle: 'h23',
  }).formatToParts(date).map(part => [part.type, part.value]))
  return `${parts.year}-${parts.month}-${parts.day} ${parts.hour}:${parts.minute}:${parts.second}`
}

export function filterAuditRows(rows, filters = {}) {
  const keyword = String(filters.keyword || '').trim().toLowerCase()
  const outcome = filters.outcome || ''
  const role = filters.role || ''
  return (rows || []).filter(row => {
    if (outcome && row.outcome !== outcome) return false
    if (role && row.role !== role) return false
    if (!keyword) return true
    const haystack = [
      row.actor_name,
      row.actor_id,
      auditRoleLabel(row.role),
      row.action,
      auditActionLabel(row.action),
      row.target_type,
      row.target_id,
      auditTargetLabel(row.target_type, row.target_id),
      row.outcome,
      auditOutcomeLabel(row.outcome),
      row.error_code,
      row.trace_id,
    ].filter(value => value !== null && value !== undefined).join(' ').toLowerCase()
    return haystack.includes(keyword)
  })
}
