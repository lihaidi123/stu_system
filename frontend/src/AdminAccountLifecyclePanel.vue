<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { ElMessageBox } from 'element-plus'

const props = defineProps({
  account: { type: Object, required: true },
  busy: { type: Boolean, default: false },
  allowDelete: { type: Boolean, default: true },
})

const emit = defineEmits(['edit', 'remove', 'changeRole', 'changeStatus', 'resetPassword'])
const mode = ref('view')
const draft = reactive({ realName: '', email: '', phone: '' })
const nextRole = ref('')
const nextStatus = ref('')
const resetPasswordValue = ref('')

const roleLabels = { ADMIN: '管理员', TEACHER: '教师', COUNSELOR: '辅导员', STUDENT: '学生' }
const accountId = computed(() => props.account?.id ?? '')
const businessNo = computed(() => props.account?.businessNo ?? props.account?.business_no ?? '')
const username = computed(() => props.account?.username ?? '')
const realName = computed(() => props.account?.realName ?? props.account?.real_name ?? '')
const email = computed(() => props.account?.email ?? '')
const phone = computed(() => props.account?.phone ?? '')
const studentId = computed(() => props.account?.studentId ?? props.account?.student_id ?? '')
const roleLabel = computed(() => roleLabels[props.account?.role] || props.account?.role || '—')
const statusLabel = computed(() => props.account?.status === 'ACTIVE' ? '启用' : props.account?.status === 'DISABLED' ? '禁用' : props.account?.status || '—')
const passwordChangeLabel = computed(() => Boolean(props.account?.mustChangePassword ?? props.account?.must_change_password) ? '首次登录后必须修改' : '无需首次改密')

function syncDraft(account) {
  draft.realName = account?.realName ?? account?.real_name ?? ''
  draft.email = account?.email ?? ''
  draft.phone = account?.phone ?? ''
}

watch(() => props.account, syncDraft, { immediate: true })
watch(() => props.account, account => {
  nextRole.value = account?.role || ''
  nextStatus.value = account?.status || ''
  resetPasswordValue.value = ''
}, { immediate: true })

function beginEdit() {
  syncDraft(props.account)
  mode.value = 'edit'
}

function cancelEdit() {
  syncDraft(props.account)
  mode.value = 'view'
}

function saveEdit() {
  if (props.busy) return
  const nextRealName = draft.realName.trim()
  if (!nextRealName) return
  emit('edit', {
    id: accountId.value,
    realName: nextRealName,
    email: draft.email.trim() || null,
    phone: draft.phone.trim() || null,
  })
  mode.value = 'view'
}

async function confirmRemove() {
  if (props.busy) return
  const label = businessNo.value || username.value || String(accountId.value)
  const message = studentId.value
    ? '确认逻辑删除账户 ' + label + '？该账户仍绑定学生档案，删除时会先解除绑定；学生档案保留，该账户将不能继续登录。'
    : '确认逻辑删除账户 ' + label + '？该账户将不能继续登录。'
  try {
    await ElMessageBox.confirm(message, '逻辑删除账户', {
      type: 'warning',
      confirmButtonText: '确认删除',
      cancelButtonText: '取消',
    })
    emit('remove', props.account, Boolean(studentId.value))
  } catch {
    // Cancelled or closed: keep the account untouched.
  }
}

function saveRole() {
  if (!props.busy && nextRole.value && nextRole.value !== props.account?.role) {
    emit('changeRole', { id: accountId.value, role: nextRole.value })
  }
}

function saveStatus() {
  if (!props.busy && nextStatus.value && nextStatus.value !== props.account?.status) {
    emit('changeStatus', { id: accountId.value, status: nextStatus.value })
  }
}

function resetPassword() {
  if (!props.busy && resetPasswordValue.value) {
    emit('resetPassword', { id: accountId.value, newPassword: resetPasswordValue.value })
  }
}
</script>

<template>
  <section class="account-lifecycle" :aria-labelledby="'account-lifecycle-title-' + accountId">
    <header class="account-lifecycle__header">
      <div>
        <p class="account-lifecycle__eyebrow">账户管理</p>
        <h2 :id="'account-lifecycle-title-' + accountId">{{ realName || username || '账户详情' }}</h2>
      </div>
      <div class="account-lifecycle__actions">
        <template v-if="mode === 'view'">
          <button type="button" class="account-lifecycle__button" :disabled="busy" @click="beginEdit">编辑资料</button>
          <button v-if="allowDelete" type="button" class="account-lifecycle__button account-lifecycle__button--danger" :disabled="busy" @click="confirmRemove">逻辑删除</button>
        </template>
        <template v-else>
          <button type="button" class="account-lifecycle__button" :disabled="busy" @click="cancelEdit">取消</button>
          <button type="submit" form="account-lifecycle-edit-form" class="account-lifecycle__button account-lifecycle__button--primary" :disabled="busy">
            {{ busy ? '正在保存…' : '保存资料' }}
          </button>
        </template>
      </div>
    </header>

    <p v-if="busy" class="account-lifecycle__status" role="status" aria-live="polite">正在处理账户…</p>

    <form v-if="mode === 'edit'" id="account-lifecycle-edit-form" class="account-lifecycle__grid" @submit.prevent="saveEdit">
      <label class="account-lifecycle__field">
        <span>学号 / 工号</span>
        <input :value="businessNo" aria-label="学号或工号（只读）" readonly />
      </label>
      <label class="account-lifecycle__field">
        <span>用户名</span>
        <input :value="username" aria-label="用户名（只读）" readonly />
      </label>
      <label class="account-lifecycle__field">
        <span>姓名</span>
        <input v-model="draft.realName" aria-label="账户姓名" autocomplete="name" maxlength="80" required />
      </label>
      <label class="account-lifecycle__field">
        <span>邮箱</span>
        <input v-model="draft.email" aria-label="账户邮箱" type="email" autocomplete="email" maxlength="254" />
      </label>
      <label class="account-lifecycle__field">
        <span>手机号</span>
        <input v-model="draft.phone" aria-label="账户手机号" type="tel" inputmode="tel" autocomplete="tel" maxlength="32" />
      </label>
    </form>

    <dl v-else class="account-lifecycle__grid">
      <div class="account-lifecycle__field"><dt>学号 / 工号</dt><dd>{{ businessNo || '—' }}</dd></div>
      <div class="account-lifecycle__field"><dt>用户名</dt><dd>{{ username || '—' }}</dd></div>
      <div class="account-lifecycle__field"><dt>姓名</dt><dd>{{ realName || '—' }}</dd></div>
      <div class="account-lifecycle__field"><dt>邮箱</dt><dd>{{ email || '未设置' }}</dd></div>
      <div class="account-lifecycle__field"><dt>手机号</dt><dd>{{ phone || '未设置' }}</dd></div>
      <div class="account-lifecycle__field"><dt>角色</dt><dd>{{ roleLabel }}</dd></div>
      <div class="account-lifecycle__field"><dt>状态</dt><dd>{{ statusLabel }}</dd></div>
      <div v-if="account?.role === 'STUDENT'" class="account-lifecycle__field"><dt>学生档案绑定</dt><dd>{{ studentId ? '已绑定' : '未绑定' }}</dd></div>
      <div class="account-lifecycle__field"><dt>密码状态</dt><dd>{{ passwordChangeLabel }}</dd></div>
    </dl>

    <section v-if="mode === 'view'" class="account-lifecycle__admin-controls" aria-label="管理员账户操作">
      <form class="account-lifecycle__operation" @submit.prevent="saveRole">
        <label class="account-lifecycle__field">
          <span>设置角色</span>
          <select v-model="nextRole" aria-label="设置账户角色" :disabled="busy">
            <option value="ADMIN">管理员</option>
            <option value="TEACHER">教师</option>
            <option value="COUNSELOR">辅导员</option>
            <option value="STUDENT">学生</option>
          </select>
        </label>
        <button type="submit" class="account-lifecycle__button" :disabled="busy || nextRole === account.role">更新角色</button>
      </form>
      <form class="account-lifecycle__operation" @submit.prevent="saveStatus">
        <label class="account-lifecycle__field">
          <span>设置状态</span>
          <select v-model="nextStatus" aria-label="设置账户状态" :disabled="busy">
            <option value="ACTIVE">启用</option>
            <option value="DISABLED">禁用</option>
          </select>
        </label>
        <button type="submit" class="account-lifecycle__button" :disabled="busy || nextStatus === account.status">更新状态</button>
      </form>
      <form class="account-lifecycle__operation" @submit.prevent="resetPassword">
        <label class="account-lifecycle__field">
          <span>重置密码</span>
          <input v-model="resetPasswordValue" type="password" autocomplete="new-password" aria-label="新密码" minlength="8" maxlength="128" :disabled="busy" required />
        </label>
        <button type="submit" class="account-lifecycle__button" :disabled="busy || !resetPasswordValue">重置密码</button>
      </form>
    </section>

    <p class="account-lifecycle__note">学号 / 工号和用户名用于身份识别；修改资料不会在界面中显示或请求密码摘要。</p>
  </section>
</template>

<style scoped>
.account-lifecycle {
  --account-ink: #25342e;
  --account-muted: #68766f;
  --account-line: #dce5dc;
  --account-surface: #fff;
  --account-soft: #f5f8f3;
  --account-accent: #216c50;
  --account-danger: #a5332b;
  min-width: 0;
  padding: 20px;
  border: 1px solid var(--account-line);
  border-radius: 14px;
  background: var(--account-surface);
  color: var(--account-ink);
}

.account-lifecycle__header,
.account-lifecycle__actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.account-lifecycle__header { margin-bottom: 18px; }
.account-lifecycle__eyebrow { margin: 0 0 5px; color: var(--account-muted); font-size: 12px; }
.account-lifecycle h2 { margin: 0; font-size: 20px; line-height: 1.35; }
.account-lifecycle__actions { flex-wrap: wrap; }

.account-lifecycle__button {
  min-height: 38px;
  padding: 8px 13px;
  border: 1px solid var(--account-line);
  border-radius: 10px;
  background: #fff;
  color: var(--account-ink);
  font: inherit;
  cursor: pointer;
}

.account-lifecycle__button--primary { border-color: var(--account-accent); background: var(--account-accent); color: #fff; }
.account-lifecycle__button--danger { border-color: #e7c9c5; color: var(--account-danger); }
.account-lifecycle__button:disabled { cursor: not-allowed; opacity: 0.6; }
.account-lifecycle :is(button, input):focus-visible { outline: 2px solid #2c7c57; outline-offset: 2px; }

.account-lifecycle__grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
  margin: 0;
}

.account-lifecycle__admin-controls {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 12px;
  margin-top: 14px;
}

.account-lifecycle__operation {
  display: flex;
  min-width: 0;
  align-items: end;
  gap: 10px;
  padding: 12px;
  border: 1px solid var(--account-line);
  border-radius: 10px;
  background: var(--account-soft);
}

.account-lifecycle__operation .account-lifecycle__field {
  flex: 1;
  min-width: 0;
  padding: 0;
  border: 0;
  border-radius: 0;
  background: transparent;
}

.account-lifecycle__field {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 6px;
  padding: 12px;
  border: 1px solid var(--account-line);
  border-radius: 10px;
  background: var(--account-soft);
  font-size: 13px;
}

.account-lifecycle__field > span,
.account-lifecycle__field > dt { color: var(--account-muted); font-size: 12px; }
.account-lifecycle__field > dd { min-height: 20px; margin: 0; overflow-wrap: anywhere; }

.account-lifecycle__field input {
  width: 100%;
  min-height: 38px;
  padding: 8px 10px;
  border: 1px solid #cbd8ce;
  border-radius: 8px;
  background: #fff;
  color: var(--account-ink);
  font: inherit;
}

.account-lifecycle__field select {
  width: 100%;
  min-height: 38px;
  padding: 8px 10px;
  border: 1px solid #cbd8ce;
  border-radius: 8px;
  background: #fff;
  color: var(--account-ink);
  font: inherit;
}

.account-lifecycle__field input[readonly] { background: #eef2ed; color: #56645d; }
.account-lifecycle__status { margin: 0 0 14px; color: var(--account-muted); font-size: 13px; }
.account-lifecycle__note { margin: 14px 0 0; color: var(--account-muted); font-size: 12px; line-height: 1.5; }

@media (max-width: 560px) {
  .account-lifecycle__header { align-items: flex-start; flex-direction: column; }
  .account-lifecycle__grid { grid-template-columns: minmax(0, 1fr); }
  .account-lifecycle__admin-controls { grid-template-columns: minmax(0, 1fr); }
}
</style>
