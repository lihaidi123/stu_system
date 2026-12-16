<script setup>
import { computed, ref } from 'vue'
import axios from 'axios'
import { ElButton, ElIcon, ElInput, ElOption, ElSelect } from 'element-plus'
import { Delete, Plus } from '@element-plus/icons-vue'

const props = defineProps({
  departments: { type: Array, default: () => [] },
  classes: { type: Array, default: () => [] },
  busy: { type: Boolean, default: false },
})
const emit = defineEmits(['created'])
const api = axios.create({ baseURL: '/api/v1' })
api.interceptors.request.use(config => {
  const token = localStorage.getItem('token')
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

let nextRowId = 1
const rows = ref([newRow()])
const saving = ref(false)
const error = ref('')
const errorCode = ref('')
const result = ref(null)
const submitDisabled = computed(() => saving.value || props.busy || rows.value.length === 0)

function newRow() {
  return { key: nextRowId++, studentNo: '', fullName: '', gender: '', major: '', departmentId: '', classId: '' }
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

function classesFor(row) {
  return props.classes.filter(item => String(item.department_id) === String(row.departmentId))
}

function changeDepartment(row) {
  if (!classesFor(row).some(item => String(item.id) === String(row.classId))) row.classId = ''
}

function validate() {
  for (let index = 0; index < rows.value.length; index++) {
    const row = rows.value[index]
    if (!row.studentNo.trim() || !row.fullName.trim() || !row.major.trim() || !row.departmentId || !row.classId) {
      errorCode.value = 'VALIDATION_ERROR'
      error.value = `请补全第 ${index + 1} 条档案的学号、姓名、专业、学院和班级。`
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
    studentNo: row.studentNo.trim(),
    fullName: row.fullName.trim(),
    gender: row.gender || null,
    major: row.major.trim(),
    departmentId: String(row.departmentId),
    classId: String(row.classId),
  }))
  try {
    const { data } = await api.post('/admin/students/batch', payload)
    result.value = data.data
    rows.value = [newRow()]
    emit('created', data.data)
  } catch (failure) {
    errorCode.value = failure.response?.data?.code || 'STUDENT_BATCH_FAILED'
    error.value = failure.response?.data?.message || '学生档案批次未写入，请检查各行后重试。'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <section class="student-batch-panel" aria-labelledby="student-batch-title">
    <header class="student-batch-panel__header">
      <div>
        <h2 id="student-batch-title">批量新增学生档案</h2>
      </div>
      <div class="student-batch-panel__header-actions">
        <span>{{ rows.length }} / 1000 条</span>
        <ElButton :disabled="saving || busy || rows.length >= 1000" @click="addRow"><ElIcon><Plus /></ElIcon>添加一行</ElButton>
      </div>
    </header>

    <div v-if="error" class="student-batch-panel__error" role="alert" aria-live="polite">
      <strong v-if="errorCode">{{ errorCode }}</strong><span>{{ error }}</span>
    </div>
    <p v-if="result" class="student-batch-panel__success" role="status" aria-live="polite">已新增 {{ result.created }} 条学生档案。</p>

    <div class="student-batch-panel__rows" aria-label="学生档案批次表单">
      <fieldset v-for="(row, index) in rows" :key="row.key" class="student-batch-row" :disabled="saving || busy">
        <legend>第 {{ index + 1 }} 条</legend>
        <div class="student-batch-row__fields">
          <label>学号<input v-model="row.studentNo" required maxlength="32" autocomplete="off" /></label>
          <label>姓名<input v-model="row.fullName" required maxlength="80" autocomplete="name" /></label>
          <label>性别<ElSelect v-model="row.gender" clearable placeholder="未填写"><ElOption label="男" value="MALE"/><ElOption label="女" value="FEMALE"/><ElOption label="其他" value="OTHER"/></ElSelect></label>
          <label>专业<input v-model="row.major" required maxlength="100" /></label>
          <label>学院<ElSelect v-model="row.departmentId" placeholder="选择学院" @change="changeDepartment(row)"><ElOption v-for="department in departments" :key="department.id" :label="department.name" :value="String(department.id)"/></ElSelect></label>
          <label>班级<ElSelect v-model="row.classId" placeholder="先选择学院，再选择班级" :disabled="!row.departmentId"><ElOption v-for="item in classesFor(row)" :key="item.id" :label="item.name" :value="String(item.id)"/></ElSelect></label>
        </div>
        <ElButton v-if="rows.length > 1" class="student-batch-row__remove" text type="danger" :aria-label="`删除第 ${index + 1} 条`" @click="removeRow(index)"><ElIcon><Delete /></ElIcon>移除此行</ElButton>
      </fieldset>
    </div>

    <footer class="student-batch-panel__footer">
      <ElButton type="primary" :loading="saving" :disabled="submitDisabled" @click="submit">完整校验并新增 {{ rows.length }} 条</ElButton>
    </footer>
  </section>
</template>

<style scoped>
.student-batch-panel { display: grid; gap: 18px; padding: 22px; border: 1px solid #dce5dc; border-radius: 14px; background: #fff; color: #24322c; }
.student-batch-panel__header, .student-batch-panel__header-actions, .student-batch-panel__footer { display: flex; align-items: center; justify-content: space-between; gap: 14px; }
.student-batch-panel__header h2 { margin: 0; font-size: 19px; line-height: 1.35; }
.student-batch-panel__header-actions { flex: 0 0 auto; color: #68766f; font-size: 13px; }
.student-batch-panel__rows { display: grid; gap: 12px; }
.student-batch-row { min-width: 0; margin: 0; padding: 15px; border: 1px solid #e2e9e2; border-radius: 11px; }
.student-batch-row legend { padding: 0 6px; color: #3d5e4b; font-size: 13px; font-weight: 650; }
.student-batch-row__fields { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; }
.student-batch-row__fields label { display: grid; min-width: 0; gap: 6px; color: #45544b; font-size: 13px; }
.student-batch-row__fields input { box-sizing: border-box; width: 100%; min-width: 0; height: 32px; padding: 5px 9px; border: 1px solid #cfdacf; border-radius: 7px; color: #26362d; font: inherit; }
.student-batch-row__fields input:focus-visible { outline: 2px solid #216c50; outline-offset: 2px; }
.student-batch-row__remove { margin-top: 9px; }
.student-batch-panel__error, .student-batch-panel__success { display: flex; gap: 9px; margin: 0; padding: 10px 12px; border-radius: 8px; font-size: 13px; line-height: 1.5; }
.student-batch-panel__error { color: #9b312b; background: #fff4f2; }
.student-batch-panel__success { color: #286344; background: #f0f8f1; }
.student-batch-panel__footer { justify-content: flex-end; flex-wrap: wrap; }
@media (max-width: 850px) { .student-batch-row__fields { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
@media (max-width: 540px) { .student-batch-panel__header { align-items: flex-start; flex-direction: column; } .student-batch-row__fields { grid-template-columns: minmax(0, 1fr); } .student-batch-panel__footer { align-items: stretch; flex-direction: column; } }
</style>
