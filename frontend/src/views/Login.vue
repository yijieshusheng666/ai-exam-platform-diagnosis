<template>
  <div class="login-wrap">
    <div class="login-card">
      <div class="brand">
        <div class="logo"><Icon name="exam" :size="24" :stroke="1.7" /></div>
        <div>
          <h1>基于AI学情诊断与自动组卷的在线考试平台</h1>
          <p class="muted small">请使用学校分配的账号登录</p>
        </div>
      </div>

      <div v-if="error" class="alert error">
        <Icon name="alert" :size="16" /> {{ error }}
      </div>

      <div class="field">
        <label for="username">用户名</label>
        <input v-model="form.username" id="username" autocomplete="username" placeholder="请输入用户名" @keyup.enter="submit" />
      </div>
      <div class="field">
        <label for="password">密码</label>
        <input v-model="form.password" id="password" type="password" autocomplete="current-password"
          placeholder="请输入密码" @keyup.enter="submit" />
      </div>
      <button class="primary submit" :disabled="loading" @click="submit">
        {{ loading ? '登录中…' : '登录' }}
      </button>

      <div v-if="demo" class="demo">
        <div class="muted small mb8">演示账号（密码均为 123456）</div>
        <div class="demo-grid">
          <button v-for="d in demos" :key="d.u" class="demo-btn" @click="fill(d.u)">
            <Icon :name="d.icon" :size="18" />
            <span class="demo-label">{{ d.label }}</span>
            <span class="demo-user">{{ d.u }}</span>
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import api from '@/api'
import Icon from '@/components/Icon.vue'
import { auth } from '@/stores/auth'

const router = useRouter()
const form = reactive({ username: '', password: '' })
const loading = ref(false)
const error = ref('')

const demo = ref(false)
api.get('/auth/config').then(config => { demo.value = config.demo }).catch(() => {})
const demos = [
  { u: 'stu11', label: '学生', icon: 'user' },
  { u: 'teacher1', label: '教师', icon: 'grading' },
  { u: 'zuzhang', label: '教研组长', icon: 'review' },
  { u: 'jiaowu', label: '教务管理员', icon: 'chart' },
  { u: 'admin', label: '系统管理员', icon: 'shield' }
]

function fill(u) {
  form.username = u
  form.password = '123456'
}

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
.brand { display: flex; gap: 14px; align-items: flex-start; margin-bottom: 24px; }
.logo {
  width: 46px; height: 46px; border-radius: 12px; flex-shrink: 0;
  background: linear-gradient(145deg, #5a9bf0, #3f7fd8); color: #fff;
  display: flex; align-items: center; justify-content: center;
}
h1 { font-size: 16px; margin: 0 0 3px; line-height: 1.5; font-weight: 600; }
.submit { width: 100%; padding: 9px 16px; margin-top: 4px; }
.demo { margin-top: 24px; border-top: 1px solid var(--border); padding-top: 16px; }
.demo-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; }
.demo-btn {
  display: flex; flex-direction: column; align-items: center; gap: 3px;
  padding: 10px 6px; border-radius: var(--radius-sm);
  border: 1px solid var(--border); background: var(--panel-soft);
  color: var(--text-secondary);
}
.demo-btn:hover { border-color: var(--primary-soft-border); background: var(--primary-soft); color: var(--primary-hover); }
.demo-label { font-size: 13px; }
.demo-user { font-size: 11px; color: var(--muted); }
@media (max-width: 520px) {
  .login-wrap { padding: 14px; }
  .login-card { padding: 24px 18px; }
  .demo-grid { grid-template-columns: repeat(2, 1fr); }
}
</style>
