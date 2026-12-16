<script setup>
import { reactive, ref } from 'vue'
import axios from 'axios'
import { ElButton, ElInput } from 'element-plus'

const props = defineProps({ user: { type: Object, default: null } })
const emit = defineEmits(['completed', 'logout'])
const api = axios.create({ baseURL: '/api/v1' })
api.interceptors.request.use(config => {
  const token = localStorage.getItem('token')
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})
const form = reactive({ currentPassword: '', newPassword: '', confirmPassword: '' })
const saving = ref(false)
const error = ref('')

async function changePassword() {
  error.value = ''
  if (!form.currentPassword || !form.newPassword) {
    error.value = '请填写当前密码和新密码'
    return
  }
  if (form.newPassword !== form.confirmPassword) {
    error.value = '两次输入的新密码不一致'
    return
  }
  saving.value = true
  try {
    await api.put('/me/password', {
      oldPassword: form.currentPassword,
      newPassword: form.newPassword,
    })
    form.currentPassword = ''
    form.newPassword = ''
    form.confirmPassword = ''
    emit('completed')
  } catch (failure) {
    const code = failure.response?.data?.code
    error.value = code === 'CURRENT_PASSWORD_INVALID' ? '当前密码不正确' :
      code === 'INVALID_PASSWORD' ? '新密码须为8至20位，并包含大小写字母、数字、特殊字符中的至少三类' :
        code === 'PASSWORD_REUSE' ? '新密码不能与当前密码相同' :
          failure.response?.data?.message || '密码暂时无法更新，请重试'
  } finally {
    saving.value = false
  }
}

async function logout() {
  try { await api.post('/auth/logout') } catch { /* Local sign-out still ends this browser session. */ }
  emit('logout', props.user?.username || '', '已退出登录')
}
</script>

<template>
  <main class="forced-password-page">
    <section class="forced-password-card" aria-labelledby="forced-password-title">
      <p class="forced-password-eyebrow">首次登录安全设置</p>
      <h1 id="forced-password-title">请先修改初始密码</h1>
      <p class="forced-password-description">{{ user?.realName || user?.username || '当前账户' }} 使用临时密码登录。修改后请使用新密码重新登录。</p>
      <form class="forced-password-form" @submit.prevent="changePassword">
        <label>当前临时密码<el-input v-model="form.currentPassword" type="password" autocomplete="current-password" show-password aria-label="当前临时密码" /></label>
        <label>新密码<el-input v-model="form.newPassword" type="password" autocomplete="new-password" show-password aria-label="新密码" /></label>
        <label>再次输入新密码<el-input v-model="form.confirmPassword" type="password" autocomplete="new-password" show-password aria-label="再次输入新密码" /></label>
        <p class="forced-password-hint">密码长度为 8–20 位，至少包含大写字母、小写字母、数字、特殊字符中的三类。</p>
        <p v-if="error" class="forced-password-error" role="alert">{{ error }}</p>
        <ElButton native-type="submit" type="primary" :loading="saving" class="forced-password-submit">更新密码</ElButton>
      </form>
      <button type="button" class="forced-password-logout" :disabled="saving" @click="logout">退出登录</button>
    </section>
  </main>
</template>

<style scoped>
.forced-password-page { min-height: 100vh; display: grid; place-items: center; padding: 24px; background: #f3f6f2; color: #24322c; }
.forced-password-card { width: min(100%, 440px); padding: 32px; border: 1px solid #dfe8df; border-radius: 18px; background: #fff; box-shadow: 0 18px 50px rgb(34 61 46 / 9%); }
.forced-password-eyebrow { margin: 0 0 8px; color: #407457; font-size: 13px; font-weight: 650; }
.forced-password-card h1 { margin: 0; font-size: 25px; line-height: 1.3; }
.forced-password-description { margin: 12px 0 24px; color: #65736c; line-height: 1.6; }
.forced-password-form { display: grid; gap: 16px; }
.forced-password-form label { display: grid; gap: 7px; color: #3e4c45; font-size: 14px; font-weight: 600; }
.forced-password-hint { margin: -5px 0 0; color: #6d7a73; font-size: 12px; line-height: 1.55; }
.forced-password-error { margin: 0; color: #a8342d; font-size: 13px; }
.forced-password-submit { width: 100%; min-height: 42px; }
.forced-password-logout { display: block; margin: 16px auto 0; border: 0; background: transparent; color: #50645a; font: inherit; cursor: pointer; }
.forced-password-logout:focus-visible { outline: 2px solid #216c50; outline-offset: 3px; border-radius: 4px; }
@media (max-width: 520px) { .forced-password-card { padding: 24px; } }
</style>
