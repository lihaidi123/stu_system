<script setup>
import { computed, onMounted, ref } from 'vue'
import axios from 'axios'
import { ElButton, ElIcon, ElInputNumber, ElOption, ElSelect } from 'element-plus'
import { Delete, Plus } from '@element-plus/icons-vue'

const props = defineProps({
  courses: { type: Array, default: () => [] },
  terms: { type: Array, default: () => [] },
  studentSearchPath: { type: String, default: '/students' },
  busy: { type: Boolean, default: false },
})
const emit = defineEmits(['saved'])
const api = axios.create({ baseURL: '/api/v1' })
api.interceptors.request.use(config => {
  const token = localStorage.getItem('token')
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

let nextRowId = 1
let studentSearchId = 0
const rows = ref([newRow()])
const saving = ref(false)
const error = ref('')
const errorCode = ref('')
const result = ref(null)
const studentOptions = ref([])
const studentLoading = ref(false)
const studentCache = new Map()
const submitDisabled = computed(() => saving.value || props.busy || rows.value.length === 0)

onMounted(() => { searchStudents('') })

function newRow() {
  return { key: nextRowId++, studentId: '', courseId: '', termId: '', assessmentType: 'EXAM', score: null, credits: null }
}

function addRow() {
  error.value = ''
  errorCode.value = ''
  result.value = null
  if (rows.value.length >= 1000) return
  rows.value.push(newRow())
}

function removeRow(index) {
  error.value = ''
  errorCode.value = ''
  result.value = null
  if (rows.value.length > 1) rows.value.splice(index, 1)
}

async function searchStudents(keyword = '') {
  const request = ++studentSearchId
  studentLoading.value = true
  try {
    const { data } = await api.get(props.studentSearchPath, {
      params: { page: 1, pageSize: 100, keyword: keyword || undefined },
    })
    if (request !== studentSearchId) return
    const items = data.data.items || []
    items.forEach(student => studentCache.set(String(student.id), student))
    studentOptions.value = items
  } catch (failure) {
    if (request === studentSearchId) {
      errorCode.value = failure.response?.data?.code || 'STUDENT_OPTIONS_FAILED'
      error.value = failure.response?.data?.message || '学生选项暂时无法读取'
    }
  } finally {
    if (request === studentSearchId) studentLoading.value = false
  }
}

function studentOptionsFor(row) {
  if (!row.studentId || studentOptions.value.some(student => String(student.id) === String(row.studentId))) {
    return studentOptions.value
  }
  const cached = studentCache.get(String(row.studentId))
  return cached ? [cached, ...studentOptions.value] : studentOptions.value
}

function validate() {
  for (let index = 0; index < rows.value.length; index++) {
    const row = rows.value[index]
    if (!row.studentId || !row.courseId || !row.termId || row.score === null || row.score === undefined || row.score === ''
      || row.credits === null || row.credits === undefined || row.credits === '') {
      errorCode.value = 'VALIDATION_ERROR'
      error.value = `请补全第 ${index + 1} 条成绩的学生、课程、学期、成绩和学分。`
      return false
    }
    if (row.score < 0 || row.score > 100) {
      errorCode.value = 'VALIDATION_ERROR'
      error.value = `第 ${index + 1} 条成绩必须在 0 到 100 之间。`
      return false
    }
    if (row.credits < 0 || row.credits > 999.99) {
      errorCode.value = 'VALIDATION_ERROR'
      error.value = `第 ${index + 1} 条学分必须在 0 到 999.99 之间。`
      return false
    }
  }
  return true
}

async function submit() {
  if (submitDisabled.value || !validate()) return
  saving.value = true
  error.value = ''
  errorCode.value = ''
  result.value = null
  const payload = rows.value.map(row => ({
    studentId: row.studentId,
    courseId: row.courseId,
    termId: row.termId,
    assessmentType: row.assessmentType || 'EXAM',
    score: row.score,
    credits: row.credits,
  }))
  try {
    const { data } = await api.post('/grades/batch', payload)
    result.value = data.data
    rows.value = [newRow()]
    emit('saved', data.data)
  } catch (failure) {
    errorCode.value = failure.response?.data?.code || 'GRADE_BATCH_FAILED'
    error.value = failure.response?.data?.message || '成绩批次未写入，请检查各行后重试。'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <section class="grade-batch-panel" aria-labelledby="grade-batch-title">
    <header class="grade-batch-panel__header">
      <div>
        <h2 id="grade-batch-title">批量录入成绩</h2>
      </div>
      <div class="grade-batch-panel__header-actions">
        <span>{{ rows.length }} / 1000 条</span>
        <ElButton :disabled="saving || busy || rows.length >= 1000" @click="addRow"><ElIcon><Plus /></ElIcon>添加一行</ElButton>
      </div>
    </header>

    <div v-if="error" class="grade-batch-panel__error" role="alert" aria-live="polite">
      <strong v-if="errorCode">{{ errorCode }}</strong><span>{{ error }}</span>
    </div>
    <p v-if="result" class="grade-batch-panel__success" role="status" aria-live="polite">已新增 {{ result.created }} 条成绩。</p>

    <div class="grade-batch-panel__rows" aria-label="成绩批次表单">
      <fieldset v-for="(row, index) in rows" :key="row.key" class="grade-batch-row" :disabled="saving || busy">
        <legend>第 {{ index + 1 }} 条</legend>
        <div class="grade-batch-row__fields">
          <label>学生<ElSelect v-model="row.studentId" filterable remote :remote-method="searchStudents" :loading="studentLoading" placeholder="搜索并选择学生"><ElOption v-for="student in studentOptionsFor(row)" :key="student.id" :label="`${student.student_no} · ${student.full_name}`" :value="student.id"/></ElSelect></label>
          <label>课程<ElSelect v-model="row.courseId" placeholder="选择课程"><ElOption v-for="course in courses" :key="course.id" :label="course.name" :value="course.id"/></ElSelect></label>
          <label>学期<ElSelect v-model="row.termId" placeholder="选择学期"><ElOption v-for="term in terms" :key="term.id" :label="term.name" :value="term.id"/></ElSelect></label>
          <label>考核类型<ElSelect v-model="row.assessmentType"><ElOption label="考试" value="EXAM"/><ElOption label="考查" value="ASSESSMENT"/></ElSelect></label>
          <label>成绩<ElInputNumber v-model="row.score" :min="0" :max="100" :precision="2"/></label>
          <label>学分快照<ElInputNumber v-model="row.credits" :min="0" :max="999.99" :precision="2"/></label>
        </div>
        <ElButton v-if="rows.length > 1" class="grade-batch-row__remove" text type="danger" :aria-label="`删除第 ${index + 1} 条`" @click="removeRow(index)"><ElIcon><Delete /></ElIcon>移除此行</ElButton>
      </fieldset>
    </div>

    <footer class="grade-batch-panel__footer">
      <ElButton type="primary" :loading="saving" :disabled="submitDisabled" @click="submit">完整校验并新增 {{ rows.length }} 条成绩</ElButton>
    </footer>
  </section>
</template>

<style scoped>
.grade-batch-panel { display: grid; gap: 18px; padding: 22px; border: 1px solid #dce5dc; border-radius: 14px; background: #fff; color: #24322c; }
.grade-batch-panel__header, .grade-batch-panel__header-actions, .grade-batch-panel__footer { display: flex; align-items: center; justify-content: space-between; gap: 14px; }
.grade-batch-panel__header h2 { margin: 0; font-size: 19px; line-height: 1.35; }
.grade-batch-panel__header-actions { flex: 0 0 auto; color: #68766f; font-size: 13px; }
.grade-batch-panel__rows { display: grid; gap: 12px; }
.grade-batch-row { min-width: 0; margin: 0; padding: 15px; border: 1px solid #e2e9e2; border-radius: 11px; }
.grade-batch-row legend { padding: 0 6px; color: #3d5e4b; font-size: 13px; font-weight: 650; }
.grade-batch-row__fields { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; }
.grade-batch-row__fields label { display: grid; min-width: 0; gap: 6px; color: #45544b; font-size: 13px; }
.grade-batch-row__fields :deep(.el-select), .grade-batch-row__fields :deep(.el-input-number) { width: 100%; }
.grade-batch-row__remove { margin-top: 9px; }
.grade-batch-panel__error, .grade-batch-panel__success { display: flex; gap: 9px; margin: 0; padding: 10px 12px; border-radius: 8px; font-size: 13px; line-height: 1.5; }
.grade-batch-panel__error { color: #9b312b; background: #fff4f2; }
.grade-batch-panel__success { color: #286344; background: #f0f8f1; }
.grade-batch-panel__footer { justify-content: flex-end; flex-wrap: wrap; }
@media (max-width: 850px) { .grade-batch-row__fields { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
@media (max-width: 540px) { .grade-batch-panel__header { align-items: flex-start; flex-direction: column; } .grade-batch-row__fields { grid-template-columns: minmax(0, 1fr); } .grade-batch-panel__footer { align-items: stretch; flex-direction: column; } }
</style>
