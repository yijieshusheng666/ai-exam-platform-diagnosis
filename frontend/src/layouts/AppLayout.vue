<template>
  <main v-if="route.name === 'student-take'"><router-view :key="route.path" /></main>
  <div v-else class="layout" @keydown.esc="expanded = false">
    <button v-if="expanded" class="scrim" aria-label="关闭导航" @click="expanded = false"></button>
    <aside ref="sidebar" class="side" :class="{ expanded }" @click="expanded = false">
      <router-link to="/home" class="logo" title="工作台">
        <Brand />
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

    <div class="main" :inert="expanded">
      <header class="top">
        <button ref="menuButton" class="menu-button ghost" aria-label="打开导航" :aria-expanded="expanded" @click="expanded = true"><Icon name="menu" /></button>
        <div class="crumbs"><span>{{ currentGroup }}</span><span>/</span><b>{{ currentLabel }}</b></div>
        <button class="search" aria-label="搜索功能或试卷" @click="show()">
          <Icon name="search" :size="17" /><span>搜索功能或试卷…</span><span>{{ shortcut }}</span>
        </button>
        <button class="ghost bell" aria-label="查看通知" @click="show(true)"><Icon name="bell" /></button>
        <div class="profile"><span>{{ auth.user?.realName?.slice(0,1) }}</span>{{ auth.user?.realName }}{{ auth.user?.realName === ROLE_LABEL[auth.role] ? '' : ' · ' + ROLE_LABEL[auth.role] }}</div>
      </header>
      <dialog ref="dialog" :aria-label="notices ? '通知' : '搜索'" @click.self="dialog.close()">
        <section @keydown.down.prevent="moveResult(1)" @keydown.up.prevent="moveResult(-1)">
          <div class="row">
            <b v-if="notices" class="grow">考试通知</b>
            <input v-else class="grow" v-model="keyword" placeholder="搜索功能或试卷…" aria-label="关键词" autofocus
              @keydown.enter="!$event.isComposing && results.length && go(results[0])" />
            <button class="ghost" @click="dialog.close()">关闭</button>
          </div>
          <p v-if="busy" class="muted">正在查询…</p>
          <p v-else-if="error" role="alert">{{ error }}</p>
          <p v-else-if="!results.length" class="muted">{{ notices ? '暂无考试通知' : '没有匹配的结果' }}</p>
          <button class="result" v-for="item in results" :key="item.path" @click="go(item)">
            {{ item.label }}<span class="muted small">{{ item.group }}</span>
          </button>
        </section>
      </dialog>

      <main class="content">
        <router-view :key="route.fullPath" />
      </main>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, watch, nextTick, onMounted, onUnmounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import api from '@/api'
import Brand from '@/components/Brand.vue'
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
      { path: '/student/wrong-items', label: '错题本', icon: 'bank' },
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
      { path: '/teacher/class-report', label: '班级学情', icon: 'users', roles: ['TEACHER', 'RESEARCH_LEADER'] },
      { path: '/teacher/layered-practice', label: '分层练习', icon: 'layers', roles: ['TEACHER', 'RESEARCH_LEADER'] }
    ]
  },
  {
    title: '教学概览',
    roles: ['SYS_ADMIN', 'ACADEMIC_ADMIN'],
    items: [
      { path: '/teacher/knowledge-points', label: '知识点', icon: 'tree' },
      { path: '/teacher/class-report', label: '班级学情', icon: 'users' }
    ]
  },
  {
    title: '教务与管理',
    roles: ['TEACHER', 'RESEARCH_LEADER', 'ACADEMIC_ADMIN', 'SYS_ADMIN'],
    items: [
      { path: '/admin/statistics', label: '教务统计', icon: 'report' },
      { path: '/admin/accounts', label: '组织账号', icon: 'users', roles: ['SYS_ADMIN', 'ACADEMIC_ADMIN', 'RESEARCH_LEADER', 'TEACHER'] },
      { path: '/admin/audit-logs', label: '操作审计', icon: 'clock', roles: ['SYS_ADMIN', 'ACADEMIC_ADMIN'] }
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
  return { group: '工作台', label: '概览' }
})
const currentGroup = computed(() => current.value.group)
const currentLabel = computed(() => current.value.label)

const expanded = ref(false)
const sidebar = ref(null)
const menuButton = ref(null)
const mobile = window.matchMedia('(max-width:960px)')
function resetDrawer() { expanded.value = false }
watch(expanded, async open => {
  await nextTick()
  if (open) sidebar.value?.querySelector('.active')?.focus()
  else if (mobile.matches) menuButton.value?.focus()
})
onMounted(() => mobile.addEventListener('change', resetDrawer))
onUnmounted(() => mobile.removeEventListener('change', resetDrawer))
const dialog = ref(null)
const notices = ref(false)
const keyword = ref('')
const links = ref([])
const busy = ref(false)
const error = ref('')
const shortcut = navigator.platform.includes('Mac') ? '⌘K' : 'Ctrl K'
const results = computed(() => {
  if (notices.value) return links.value
  const routes = [{ label: '工作台', path: '/home', group: '概览' }]
  for (const g of menus.value) routes.push(...g.items.map(m => ({ ...m, group: g.title })))
  const key = keyword.value.trim().toLowerCase()
  const matches = [...routes, ...links.value].filter(m => (m.group + m.label).toLowerCase().includes(key))
  if (key && auth.has('TEACHER','RESEARCH_LEADER')) matches.push({
    group: '题库维护', label: '搜索题干“' + keyword.value + '”', path: '/teacher/questions?keyword=' + encodeURIComponent(keyword.value)
  })
  return matches
})
let request = 0
async function show(notify = false) {
  if (expanded.value) expanded.value = false
  const id = ++request
  notices.value = notify
  error.value = keyword.value = ''
  links.value = []
  busy.value = true
  await nextTick()
  dialog.value?.showModal()
  try {
    const [exams, papers] = await Promise.all([
      api.get('/exams'), !notify && auth.has('TEACHER','RESEARCH_LEADER') ? api.get('/papers') : []
    ])
    if (id !== request) return
    const path = auth.has('STUDENT') ? '/student/exams' : auth.has('SYS_ADMIN') ? '/admin/statistics' : '/teacher/exams'
    const now = Date.now()
    const list = notify ? [...exams].sort((a,b) =>
      Math.abs(Date.parse(a.startAt) - now) - Math.abs(Date.parse(b.startAt) - now)).slice(0,8) : exams
    links.value = list.map(e => ({
      label: e.title, path: path + '?examId=' + e.id,
      group: !notify ? '考试' : e.scorePublished ? '成绩已发布' : Date.parse(e.endAt) <= now ? '考试已结束'
        : Date.parse(e.startAt) <= now ? '进行中' : '开考 ' + e.startAt.slice(0,16).replace('T',' ')
    })).concat(papers.map(p => ({ label: p.title, group: '试卷', path: '/teacher/papers?paperId=' + p.id })))
  } catch (e) { if (id === request) error.value = e.message }
  finally { if (id === request) busy.value = false }
}
function moveResult(step) {
  const buttons = [...dialog.value.querySelectorAll('.result')]
  const index = buttons.indexOf(document.activeElement)
  const next = index === -1 && step === -1 ? buttons.length - 1 : index + step
  const target = buttons[next] || dialog.value.querySelector('input,button')
  target?.focus()
}
function go(item) {
  dialog.value.close()
  router.push(item.path)
}
function shortcutSearch(event) {
  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k' && dialog.value && !document.querySelector('.modal-backdrop')) {
    event.preventDefault()
    if (!dialog.value.open) show()
  }
}
onMounted(() => window.addEventListener('keydown', shortcutSearch))
onUnmounted(() => window.removeEventListener('keydown', shortcutSearch))
watch(() => route.fullPath, () => {
  expanded.value = false
  document.title = currentLabel.value + ' · 智学考试'
  window.scrollTo(0,0)
}, { immediate: true })

async function logout() {
  try { await api.post('/auth/logout') } catch (e) { /* 忽略 */ }
  auth.clear()
  router.push('/login')
}
</script>

<style scoped>
.layout { display: flex; min-height: 100vh; }
.side { width: 230px; flex: none; background: #fafaf8; border-right: 1px solid var(--border);
  display: flex; flex-direction: column; position: sticky; top: 0; height: 100dvh; }
.logo, .item, .top, .crumbs, .profile, .search { display: flex; align-items: center; gap: 8px; white-space: nowrap; }
.logo, .top { height: 76px; flex: none; padding: 0 24px; border-bottom: 1px solid var(--border); }
.nav { padding: 16px; overflow-y: auto; }
.group { font-size: 12px; color: var(--muted); margin: 15px 9px 4px; }
.item { padding: 0 9px; height: 36px; margin: 1px 0; background: none; border: none; border-radius: 8px; color: var(--text); }
.item:hover, .item.active { background: #eeede9; }
.item.active { font-weight: 600; }
.active svg { color: var(--primary); }
.item.bottom { flex: none; height: 64px; margin-top: auto; border-top: 1px solid var(--border); padding: 0 24px; border-radius: 0; }
.main { flex: 1; min-width: 0; }
.top { padding: 0 32px; gap: 16px; background: white; position: sticky; top: 0; z-index: 30; }
.crumbs, .search { color: var(--muted); }
.crumbs b, .bell { color: var(--text); }
.search { margin-left: auto; padding-inline: 11px; border-color: var(--border); box-shadow: var(--shadow-sm); }
.search span:last-child { font-size: 12px; margin-left: 6px; }
.bell { padding: 4px; }
.profile span { display: grid; place-items: center; width: 34px; height: 34px; border-radius: 50%; color: #725134; background: #f3e7d4; }
.content { padding: 32px; max-width: 1500px; margin-inline: auto; }
dialog { width: min(540px,92vw); border: 0; border-radius: var(--radius); padding: 0; box-shadow: var(--shadow-lg); color: inherit; }
dialog::backdrop { background: #19233255; }
dialog section { padding: 18px; max-height: 70dvh; overflow: auto; }
dialog .row { position: sticky; top: -18px; padding-block: 12px; margin-top: -12px; background: white; }
.result { scroll-margin-top: 76px; display: flex; align-items: center; justify-content: space-between; width: 100%; gap: 10px; padding: 10px; border: 0; text-align: left; overflow-wrap: anywhere; }
.result span { flex: none; }
.menu-button { display: none; }
@media(max-width: 960px) {
  .side { position: fixed; z-index: 60; left: 0; visibility: hidden; }
  .side.expanded { visibility: visible; }
  :global(body:has(.side.expanded)) { overflow: hidden; }
  .menu-button { display: flex; align-items: center; }
  .scrim, .scrim:hover:not(:disabled) { position: fixed; inset: 0; z-index: 50; border: 0; border-radius: 0; background: #17232f50; }
  .content { padding: 20px; }
  .top { height: 60px; padding: 0 14px; gap: 8px; }
}
@media(max-width: 740px) {
  .content { padding: 18px 14px; }
  .search span, .crumbs span, .profile span { display: none; }
  .search { border: 0; box-shadow: none; padding: 5px; }
  .top { gap: 4px; padding: 0 8px; }
  .profile { display: block; max-width: 36vw; overflow: hidden; text-overflow: ellipsis; font-size: 12px; }
}
@media print { .side, .top, .scrim { display: none; } .content { padding: 0; } }
</style>
