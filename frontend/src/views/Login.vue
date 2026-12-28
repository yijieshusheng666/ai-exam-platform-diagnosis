<template>
  <div class="login-wrap">
    <form class="login-card" @submit.prevent="submit">
      <Brand />
      <h1>登录工作台</h1>
      <p class="muted">请使用学校分配的账号登录</p>

      <div v-if="error" class="alert error" role="alert">
        <Icon name="alert" :size="16" /> {{ error }}
      </div>

      <div class="field">
        <label for="username">用户名</label>
        <input v-model="form.username" id="username" name="username" autocomplete="username" placeholder="请输入用户名" />
      </div>
      <div class="field">
        <label for="password">密码</label>
        <input v-model="form.password" id="password" name="password" type="password" autocomplete="current-password"
          placeholder="请输入密码" />
      </div>
      <button class="primary submit" :disabled="loading" type="submit">
        {{ loading ? '登录中…' : '登录' }}
      </button>
    </form>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import api from '@/api'
import Brand from '@/components/Brand.vue'
import Icon from '@/components/Icon.vue'
import { auth } from '@/stores/auth'

const router = useRouter()
const form = reactive({ username: '', password: '' })
const loading = ref(false)
const error = ref('')

async function submit() {
  error.value = ''
  if (loading.value) return
  if (!form.username || !form.password) {
    error.value = '请输入用户名与密码'
    return
  }
  loading.value = true
  try {
    const data = await api.post('/auth/login', { username: form.username, password: form.password })
    auth.set(data.token, data.user)
    router.push('/home')
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-wrap {
  min-height: 100vh; display: flex; align-items: center; justify-content: center;
  background: var(--bg); padding: 24px;
}
.login-card {
  width: min(440px, 100%); background: #fff;
  border: 1px solid var(--border); border-radius: var(--radius-lg);
  padding: 32px 30px; box-shadow: var(--shadow);
}
h1 { font-size: 22px; margin: 24px 0 0; }
p { margin: 2px 0 22px; }
.submit { width: 100%; padding: 9px 16px; margin-top: 4px; }
@media (max-width: 520px) {
  .login-wrap { padding: 14px; }
  .login-card { padding: 24px 18px; }
}
</style>
