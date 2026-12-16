<script setup>
import { defineAsyncComponent, onMounted, reactive, ref } from 'vue'
import axios from 'axios'
import { ElButton, ElForm, ElFormItem, ElInput } from 'element-plus'

const RoleWorkspace = defineAsyncComponent(() => import('./RoleWorkspace.vue'))
const ForcedPasswordChange = defineAsyncComponent(() => import('./ForcedPasswordChange.vue'))
const api = axios.create({ baseURL: '/api/v1' })
const token = ref(localStorage.getItem('token'))
const identityLoading = ref(Boolean(localStorage.getItem('token')))
const currentUser = ref(JSON.parse(localStorage.getItem('user') || 'null'))
const mustChangePassword = ref(Boolean(currentUser.value?.mustChangePassword))
const loading = ref(false)
const error = ref('')
const form = reactive({ identifier: '', password: '' })

async function login() {
  loading.value = true
  error.value = ''
  try {
    const { data } = await api.post('/auth/login', {
      identifier: form.identifier,
      password: form.password
    })
    localStorage.setItem('token', data.data.token)
    localStorage.setItem('user', JSON.stringify(data.data.user))
    currentUser.value = data.data.user
    mustChangePassword.value = Boolean(data.data.mustChangePassword || data.data.user?.mustChangePassword)
    token.value = data.data.token
    form.password = ''
  } catch (failure) {
    const code = failure.response?.data?.code
    error.value = code === 'LOGIN_RATE_LIMITED' ? '登录请求过于频繁，请稍后重试' :
      code === 'RATE_LIMIT_UNAVAILABLE' ? '登录保护暂不可用，请稍后重试' : '账号或密码无效'
    form.password = ''
  } finally {
    loading.value = false
  }
}

function handleLogout(identifier = '', expiryMessage = '') {
  localStorage.removeItem('token')
  localStorage.removeItem('user')
  token.value = null
  identityLoading.value = false
  currentUser.value = null
  mustChangePassword.value = false
  form.identifier = identifier
  form.password = ''
  error.value = expiryMessage
}

onMounted(async () => {
  if (!token.value) return
  try {
    const { data } = await api.get('/me/profile', { headers: { Authorization: `Bearer ${token.value}` } })
    currentUser.value = data.data
    mustChangePassword.value = Boolean(data.data.mustChangePassword)
    localStorage.setItem('user', JSON.stringify(data.data))
  } catch (failure) {
    if (failure.response?.status === 401) handleLogout(currentUser.value?.username || '', '登录已过期，请重新登录')
    else if (failure.response?.status === 403) mustChangePassword.value = true
    else error.value = '无法读取当前账户状态，请稍后刷新页面'
  } finally {
    identityLoading.value = false
  }
})
</script>

<template>
  <main v-if="!token" class="login-page">
    <section class="login-panel" aria-labelledby="login-title">
      <div class="login-brand">学务 · 成绩管理</div>
      <el-form class="login-form" @submit.prevent="login">
        <h1 id="login-title">登录</h1>
        <el-form-item class="login-field">
          <label>用户名或学号 / 工号</label>
          <el-input v-model="form.identifier" size="large" placeholder="请输入用户名或学号 / 工号" autocomplete="username" maxlength="128" aria-label="用户名或学号 / 工号" />
        </el-form-item>
        <el-form-item class="login-field">
          <label>密码</label>
          <el-input v-model="form.password" size="large" type="password" placeholder="请输入密码" show-password autocomplete="current-password" maxlength="256" aria-label="密码" @keyup.enter="login" />
        </el-form-item>
        <p v-if="error" class="form-error" role="alert">{{ error }}</p>
        <el-button native-type="submit" type="primary" size="large" class="login-submit" :loading="loading">进入系统</el-button>
      </el-form>
    </section>
  </main>
  <main v-if="token && identityLoading" class="workspace-loading" aria-live="polite">正在确认账户状态…</main>
  <Suspense v-else-if="token && mustChangePassword">
    <component :is="ForcedPasswordChange" :user="currentUser" @completed="handleLogout(currentUser?.username || '', '初始密码已更新，请使用新密码重新登录')" @logout="handleLogout" />
    <template #fallback><main class="workspace-loading" aria-live="polite">正在准备密码修改…</main></template>
  </Suspense>
  <Suspense v-else-if="token">
    <component :is="RoleWorkspace" @logout="handleLogout" />
    <template #fallback>
      <main class="workspace-loading" aria-live="polite">正在加载工作区…</main>
    </template>
  </Suspense>
</template>
