<script setup>
import { defineAsyncComponent, reactive, ref } from 'vue'
import axios from 'axios'
import { ElButton, ElForm, ElFormItem, ElIcon, ElInput } from 'element-plus'

const RoleWorkspace = defineAsyncComponent(() => import('./RoleWorkspace.vue'))
const api = axios.create({ baseURL: '/api/v1' })
const token = ref(localStorage.getItem('token'))
const loading = ref(false)
const error = ref('')
const form = reactive({ identifier: '', password: '' })

async function login() {
  loading.value = true
  error.value = ''
  try {
    const { data } = await api.post('/auth/login', form)
    localStorage.setItem('token', data.data.token)
    localStorage.setItem('user', JSON.stringify(data.data.user))
    token.value = data.data.token
  } catch {
    error.value = '账号或密码无效'
  } finally {
    loading.value = false
  }
}

function handleLogout(identifier = '') {
  token.value = null
  form.identifier = identifier
  form.password = ''
}
</script>

<template>
  <main v-if="!token" class="login-page">
    <section class="login-panel" aria-labelledby="login-title">
      <div class="login-brand">学务 · 成绩管理</div>
      <el-form class="login-form" @submit.prevent="login">
        <h1 id="login-title">登录</h1>
        <el-form-item class="login-field">
          <label>用户名或学号 / 工号</label>
          <el-input v-model="form.identifier" size="large" placeholder="请输入用户名或学号 / 工号" autocomplete="username" aria-label="用户名或学号 / 工号" />
        </el-form-item>
        <el-form-item class="login-field">
          <label>密码</label>
          <el-input v-model="form.password" size="large" type="password" placeholder="请输入密码" show-password autocomplete="current-password" aria-label="密码" @keyup.enter="login" />
        </el-form-item>
        <p v-if="error" class="form-error" role="alert">{{ error }}</p>
        <el-button native-type="submit" type="primary" size="large" class="login-submit" :loading="loading">进入系统</el-button>
      </el-form>
    </section>
  </main>
  <Suspense v-else>
    <component :is="RoleWorkspace" @logout="handleLogout" />
    <template #fallback>
      <main class="workspace-loading" aria-live="polite">正在加载工作区…</main>
    </template>
  </Suspense>
</template>
