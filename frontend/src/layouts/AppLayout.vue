<template>
  <div class="layout">
    <!-- 深色窄图标侧栏：图标在上、文字在下，激活项反白 -->
    <aside class="side">
      <router-link to="/home" class="logo" title="首页">
        <Icon name="exam" :size="22" :stroke="1.7" />
      </router-link>

      <nav class="nav">
        <template v-for="(g, gi) in menus" :key="g.title">
          <div v-if="gi > 0" class="divider"></div>
          <router-link v-for="m in g.items" :key="m.path" :to="m.path" class="item"
            :class="{ active: route.path.startsWith(m.path) }" :title="m.label">
            <Icon :name="m.icon" :size="22" :stroke="1.6" />
            <span class="label">{{ m.label }}</span>
          </router-link>
        </template>
      </nav>

      <button class="item bottom" title="退出登录" @click="logout">
        <Icon name="logout" :size="22" :stroke="1.6" />
        <span class="label">退出</span>
      </button>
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
        <router-view />
      </main>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'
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

const current = computed(() => {
  for (const g of menus.value) {
    for (const m of g.items) {
      if (route.path.startsWith(m.path)) return { group: g.title, label: m.label }
    }
  }
  return { group: '概览', label: '首页' }
})
const currentGroup = computed(() => current.value.group)
const currentLabel = computed(() => current.value.label)

async function logout() {
  try { await api.post('/auth/logout') } catch (e) { /* 忽略 */ }
  auth.clear()
  router.push('/login')
}
</script>

<style scoped>
.layout { display: flex; min-height: 100vh; }

/* ---------- 侧栏 ---------- */
.side {
  width: 76px; flex-shrink: 0;
  background: var(--navy);
  display: flex; flex-direction: column; align-items: center;
  padding: 14px 0 12px;
  position: sticky; top: 0; height: 100vh;
}
.logo {
  width: 44px; height: 44px; border-radius: 50%;
  background: linear-gradient(145deg, #5a9bf0, #3f7fd8);
  color: #fff; display: flex; align-items: center; justify-content: center;
  margin-bottom: 16px; flex-shrink: 0;
  box-shadow: 0 2px 8px rgba(0, 0, 0, .25);
}
.logo:hover { color: #fff; opacity: .92; }
.nav { display: flex; flex-direction: column; align-items: center; gap: 2px; width: 100%; overflow-y: auto; }
.nav::-webkit-scrollbar { width: 0; }
.divider { width: 28px; height: 1px; background: rgba(255, 255, 255, .1); margin: 9px 0; }

.item {
  width: 60px; padding: 9px 0 7px; border: none; background: transparent;
  border-radius: 8px; color: var(--navy-text);
  display: flex; flex-direction: column; align-items: center; gap: 4px;
  text-decoration: none; flex-shrink: 0;
}
.item:hover { background: var(--navy-soft); color: #dbe4ef; }
.item.active { background: #fff; color: var(--navy); }
.item.active .label { color: var(--navy); font-weight: 600; }
.item .label { font-size: 11px; line-height: 1.25; letter-spacing: .01em; color: inherit; }
.item.bottom { margin-top: auto; }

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
</style>
