<script setup>
import { defineAsyncComponent, onMounted, reactive, ref } from 'vue'
import axios from 'axios'
import { ElButton, ElForm, ElFormItem, ElIcon, ElInput } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'

const RoleWorkspace = defineAsyncComponent(() => import('./RoleWorkspace.vue'))
const api = axios.create({ baseURL: '/api/v1' })
const token = ref(localStorage.getItem('token'))
const loading = ref(false)
const captchaLoading = ref(false)
const error = ref('')
const captcha = ref({ challengeId: '', image: '', expiresAt: '' })
const form = reactive({ identifier: '', password: '', captchaAnswer: '' })

async function refreshCaptcha() {
  captchaLoading.value = true
  try {
    const { data } = await api.get('/auth/captcha')
    captcha.value = data.data
  } catch {
    captcha.value = { challengeId: '', image: '', expiresAt: '' }
    error.value = '验证码暂不可用，请稍后重试'
  } finally {
    captchaLoading.value = false
  }
}

async function login() {
  if (!captcha.value.challengeId) {
    error.value = '请先获取验证码'
    return
  }
  loading.value = true
  error.value = ''
  try {
    const { data } = await api.post('/auth/login', { ...form, challengeId: captcha.value.challengeId })
    localStorage.setItem('token', data.data.token)
    localStorage.setItem('user', JSON.stringify(data.data.user))
    token.value = data.data.token
  } catch (failure) {
    const code = failure.response?.data?.code
    error.value = code === 'CAPTCHA_INVALID' ? '验证码错误或已失效' :
      code === 'CAPTCHA_RATE_LIMITED' ? '验证码请求过于频繁，请稍后重试' :
        code === 'RATE_LIMIT_UNAVAILABLE' ? '登录保护暂不可用，请稍后重试' : '账号或密码无效'
    form.password = ''
    form.captchaAnswer = ''
    await refreshCaptcha()
  } finally {
    loading.value = false
  }
}

function handleLogout(identifier = '') {
  token.value = null
  form.identifier = identifier
  form.password = ''
  form.captchaAnswer = ''
}

onMounted(() => {
  if (!token.value) refreshCaptcha()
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
        <el-form-item class="login-field">
          <label for="login-captcha-answer">验证码</label>
          <div class="captcha-row">
            <el-input id="login-captcha-answer" v-model="form.captchaAnswer" size="large" placeholder="输入图中字符" autocomplete="off" maxlength="5" aria-label="验证码" @keyup.enter="login" />
            <button class="captcha-refresh" type="button" :disabled="captchaLoading" aria-label="刷新验证码" @click="refreshCaptcha">
              <img v-if="captcha.image" :src="captcha.image" alt="登录验证码图片" />
              <el-icon v-else><Refresh /></el-icon>
            </button>
          </div>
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
