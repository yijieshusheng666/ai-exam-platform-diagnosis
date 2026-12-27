<template>
  <div class="layout">
    <aside class="side">
      <router-link to="/home" class="logo" title="工作台">
        <Icon name="exam" :size="25" /> 智学考试
      </router-link>
      <nav class="nav" aria-label="主导航">
        <router-link class="item" to="/home" active-class="active"><Icon name="home" :size="18" />工作台</router-link>
        <template v-for="g in menus" :key="g.title">
          <div class="group">{{ g.title }}</div>
          <router-link v-for="m in g.items" :key="m.path" :to="m.path" class="item"
            :class="{ active: activePath.startsWith(m.path) }">
            <Icon :name="m.icon" :size="18" />{{ m.label }}
          </router-link>
        </template>
      </nav>
      <button class="item bottom" @click="logout"><Icon name="logout" :size="18" />退出登录</button>
    </aside>

    <div class="main">
      <!-- 白色顶栏：左侧当前页签，右侧蓝色文字操作 -->
      <header class="top">
        <div class="crumbs">
          <span class="crumb-group">{{ currentGroup }}</span>
          <span class="crumb-sep">/</span>
          <span class="crumb-current">{{ currentLabel }}</span>
        </div>
        <div class="top-actions">
          <span class="role-chip">
            <Icon name="user" :size="15" :stroke="1.8" />
            {{ auth.user?.realName }}
            <em>{{ ROLE_LABEL[auth.role] }}</em>
          </span>
          <router-link to="/home" class="link-action">
            <Icon name="home" :size="16" /> 主页
          </router-link>
          <button class="link-action" @click="logout">
            <Icon name="logout" :size="16" /> 退出
          </button>
        </div>
      </header>

      <main class="content">
        <router-view :key="route.path" />
      </main>
    </div>
  </div>
</template>

<script setup>
import { computed, watch, nextTick, onMounted, onUnmounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import api from '@/api'
import Icon from '@/components/Icon.vue'
import { auth, ROLE_LABEL } from '@/stores/auth'

const route = useRoute()
const router = useRouter()

const allMenus = [
  {
    title: '学生',
    roles: ['STUDENT'],
    items: [
      { path: '/student/exams', label: '我的考试', icon: 'exam' },
      { path: '/student/report', label: '学情报告', icon: 'report' },
      { path: '/student/wrong-items', label: '错题本', icon: 'wrong' },
      { path: '/student/practice', label: '我的练习', icon: 'practice' }
    ]
  },
  {
    title: '题库与组卷',
    roles: ['TEACHER', 'RESEARCH_LEADER'],
    items: [
      { path: '/teacher/questions', label: '题库维护', icon: 'bank' },
      { path: '/teacher/review', label: '题目审核', icon: 'review', roles: ['RESEARCH_LEADER'] },
      { path: '/teacher/knowledge-points', label: '知识点', icon: 'tree', roles: ['TEACHER', 'RESEARCH_LEADER'] },
      { path: '/teacher/papers', label: '自动组卷', icon: 'paper' }
    ]
  },
  {
    title: '考试与阅卷',
    roles: ['TEACHER', 'RESEARCH_LEADER', 'ACADEMIC_ADMIN'],
    items: [
      { path: '/teacher/exams', label: '考试计划', icon: 'calendar' },
      { path: '/teacher/class-report', label: '班级学情', icon: 'chart', roles: ['TEACHER', 'RESEARCH_LEADER'] },
      { path: '/teacher/layered-practice', label: '分层练习', icon: 'layers', roles: ['TEACHER', 'RESEARCH_LEADER'] }
    ]
  },
  {
    title: '教学概览',
    roles: ['SYS_ADMIN', 'ACADEMIC_ADMIN'],
    items: [
      { path: '/teacher/knowledge-points', label: '知识点', icon: 'tree' },
      { path: '/teacher/class-report', label: '班级学情', icon: 'chart' }
    ]
  },
  {
    title: '教务与管理',
    roles: ['TEACHER', 'RESEARCH_LEADER', 'ACADEMIC_ADMIN', 'SYS_ADMIN'],
    items: [
      { path: '/admin/statistics', label: '教务统计', icon: 'report' },
      { path: '/admin/accounts', label: '组织账号', icon: 'users', roles: ['SYS_ADMIN', 'ACADEMIC_ADMIN', 'RESEARCH_LEADER', 'TEACHER'] },
      { path: '/admin/audit-logs', label: '操作审计', icon: 'shield', roles: ['SYS_ADMIN', 'ACADEMIC_ADMIN'] }
    ]
  }
]

const menus = computed(() =>
  allMenus
    .filter((g) => auth.has(...g.roles))
    .map((g) => ({
      title: g.title,
      items: g.items.filter((m) => !m.roles || auth.has(...m.roles))
    }))
    .filter((g) => g.items.length)
)

const activePath = computed(() => route.name === 'teacher-grading' ? '/teacher/exams' : route.path)
const current = computed(() => {
  if (route.name === 'teacher-grading') return { group: '考试与阅卷', label: '在线阅卷' }
  if (route.name === 'student-take') return { group: '我的考试', label: '在线作答' }
  for (const g of menus.value) {
    for (const m of g.items) {
      if (route.path.startsWith(m.path)) return { group: g.title, label: m.label }
    }
  }
  return { group: '概览', label: '首页' }
})
const currentGroup = computed(() => current.value.group)
const currentLabel = computed(() => current.value.label)

function focusMenu() {
  const nav = document.querySelector('.nav')
  const active = nav?.querySelector('.active')
  if (active && nav.scrollWidth > nav.clientWidth) nav.scrollLeft = active.offsetLeft - 16
}
onMounted(() => window.addEventListener('resize', focusMenu))
onUnmounted(() => window.removeEventListener('resize', focusMenu))
watch(() => route.path, async () => {
  document.title = currentLabel.value + ' · 智学考试'
  await nextTick()
  focusMenu()
}, { immediate: true })

async function logout() {
  try { await api.post('/auth/logout') } catch (e) { /* 忽略 */ }
  auth.clear()
  router.push('/login')
}
</script>

<style scoped>
.layout { display: flex; min-height: 100vh; }

.side { width: 196px; flex: none; background: var(--navy); padding: 18px 12px;
  display: flex; flex-direction: column; position: sticky; top: 0; height: 100vh; }
.logo, .item { display: flex; align-items: center; gap: 12px; white-space: nowrap; }
.logo { color: white; margin: 0 12px 22px; font-size: 18px; font-weight: 650; }
.logo svg { color: #91c5ff; }
.nav { overflow-y: auto; padding-bottom: 14px; }
.group { font-size: 12px; letter-spacing: .06em; color: #97adca; margin: 20px 12px 7px; }
.item { padding: 9px 13px; margin-bottom: 3px; background: none; border: none; border-radius: 7px; color: #d0daea; }
.item:hover, .item.bottom:hover { background: #263e60; color: white; }
.item.active { color: white; background: var(--primary); font-weight: 600; }
.item.bottom { margin-top: auto; justify-content: start; }
/* ---------- 主区 ---------- */
.main { flex: 1; min-width: 0; display: flex; flex-direction: column; }

.top {
  height: 52px; background: #fff;
  border-bottom: 1px solid var(--border);
  padding: 0 24px;
  display: flex; align-items: center; justify-content: space-between; gap: 16px;
  position: sticky; top: 0; z-index: 30;
}
.crumbs { display: flex; align-items: baseline; gap: 8px; min-width: 0; }
.crumb-group { color: var(--muted); font-size: 13px; }
.crumb-sep { color: #c6cfdb; font-size: 13px; }
.crumb-current {
  font-size: 15px; font-weight: 600; color: var(--text);
  position: relative; padding-bottom: 2px; white-space: nowrap;
}
.crumb-current::after {
  content: ''; position: absolute; left: 0; right: 0; bottom: -14px;
  height: 2px; background: var(--primary); border-radius: 2px;
}
.top-actions { display: flex; align-items: center; gap: 6px; }
.role-chip {
  display: inline-flex; align-items: center; gap: 6px;
  font-size: 13px; color: var(--text-secondary);
  padding: 4px 10px; border-radius: 999px; background: var(--panel-soft);
  border: 1px solid var(--border); margin-right: 6px;
}
.role-chip em { font-style: normal; color: var(--primary-hover); font-size: 12px; }

.content { padding: 24px; flex: 1; max-width: 1360px; width: 100%; }
.content { margin-inline: auto; }
@media(max-width: 900px) {
  .layout { display: block; }
  .side { position: static; width: 100%; height: auto; padding: 6px; }
  .nav { display: flex; gap: 4px; overflow-x: auto; padding: 0; }
  .item { margin: 0; padding: 9px 12px; gap: 6px; }
  .group, .logo, .item.bottom { display: none; }
  .content { padding: 14px; }
  .top { padding: 0 14px; gap: 4px; }
  .top-actions a, .crumb-group, .crumb-sep { display: none; }
  .role-chip { max-width: 46vw; white-space: nowrap; overflow: hidden; }
}
</style>
