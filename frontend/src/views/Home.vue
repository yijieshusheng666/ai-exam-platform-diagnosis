<template>
  <div>
    <div class="welcome">
      <div>
        <h2>你好，{{ auth.user?.realName }}</h2>
        <div class="muted">{{ ROLE_LABEL[auth.role] }}工作台 · {{ date }}</div>
      </div>
      <button :disabled="loading" @click="load"><Icon name="refresh" :size="16" /> 更新概览</button>
    </div>
    <div v-if="error" class="alert error" role="alert">{{ error }}</div>
    <div v-if="loading" class="card" role="status">正在读取工作台…</div>
    <div v-else-if="metrics.length" class="metrics">
      <router-link v-for="m in metrics" :key="m.label" :to="m.to" class="metric">
        <div class="row gap8"><Icon :name="m.icon" :size="18" />{{ m.label }}</div>
        <strong>{{ m.value }}</strong>
      </router-link>
    </div>

    <section v-if="nextExam" class="card next">
      <div class="grow">
        <span class="tag primary">{{ nextExam.sessionId ? '作答中' : '可入场' }}</span>
        <h3>{{ nextExam.title }}</h3>
        {{ nextExam.duration }} 分钟 · {{ nextExam.questionCount }} 题 · {{ nextExam.totalScore }} 分
      </div>
      <router-link :to="nextExam.sessionId ? '/student/exams/' + nextExam.id + '/take' : '/student/exams'">
        {{ nextExam.sessionId ? '继续作答' : '查看考试' }} →
      </router-link>
    </section>
    <div class="card">
      <div class="card-title">常用功能</div>
      <div class="entry-grid">
        <router-link v-for="e in entries" :key="e.path" :to="e.path" class="entry">
          <div class="entry-icon"><Icon :name="e.icon" :size="22" /></div>
          <div>
            <div class="entry-title">{{ e.label }}</div>
            <div class="entry-desc">{{ e.desc }}</div>
          </div>
        </router-link>
      </div>
    </div>
    <p class="muted small">学情诊断基于答题记录，仅供学习与教学参考。{{ model }}</p>
  </div>
</template>

<script setup>
import { computed, ref, onMounted } from 'vue'
import api from '@/api'
import Icon from '@/components/Icon.vue'
import { auth, ROLE_LABEL } from '@/stores/auth'

const date = new Date().toLocaleDateString('zh-CN', { month: 'long', day: 'numeric', weekday: 'long' })
const loading = ref(true)
const error = ref('')
const metrics = ref([])
const nextExam = ref(null)
const model = ref('')
async function load() {
  loading.value = true
  error.value = ''
  try {
    const [config, exams] = await Promise.all([api.get('/auth/config'), api.get('/exams')])
    model.value = { local: '当前使用本地关键词规则辅助评分。', none: '当前由教师人工评阅主观题。', remote: '当前已配置远程模型，建议分需教师确认。' }[config.modelProvider]
    const student = auth.has('STUDENT')
    const overview = []
    function add(label, value, to, icon) { overview.push({ label, value, to, icon }) }
    if (student) {
      const [wrong, practice] = await Promise.all([api.get('/wrong-items'), api.get('/practice')])
      const now = Date.now()
      const active = exams.filter(e => e.sessionStatus === 'IN_PROGRESS' && Date.parse(e.sessionDeadlineAt) > now)
      const open = exams.filter(e => !e.sessionId && !e.scorePublished && Date.parse(e.startAt) <= now && Date.parse(e.endAt) > now)
      nextExam.value = active[0] || open[0]
      add('可作答考试', open.length + active.length, '/student/exams', 'exam')
      add('已出分考试', exams.filter(e => e.myScore != null).length, '/student/report', 'report')
      add('待掌握错题', wrong.pendingCount, '/student/wrong-items', 'wrong')
      add('练习总数', practice.length, '/student/practice', 'practice')
    } else {
      if (auth.has('TEACHER', 'RESEARCH_LEADER')) {
        const [questions, papers] = await Promise.all([api.get('/questions', { status: 'PUBLISHED', pageSize: 1 }), api.get('/papers')])
        add('已发布题目', questions.total, '/teacher/questions', 'bank')
        add('试卷总数', papers.length, '/teacher/papers', 'paper')
      } else {
        const [classes, users] = await Promise.all([api.get('/organizations/classes'), api.get('/users', { pageSize: 1 })])
        add('班级数', classes.length, '/admin/accounts', 'users')
        add('账号数', users.total, '/admin/accounts', 'user')
      }
      add('考试总数', exams.length, auth.has('SYS_ADMIN') ? '/admin/statistics' : '/teacher/exams', 'calendar')
      add('已发布成绩', exams.filter(e => e.scorePublished).length, '/admin/statistics', 'chart')
    }
    metrics.value = overview
  } catch (e) { error.value = e.message }
  finally { loading.value = false }
}
onMounted(load)

const all = [
  { path: '/student/exams', label: '我的考试', icon: 'exam', desc: '在线作答、倒计时、自动保存、断线续答', roles: ['STUDENT'] },
  { path: '/student/report', label: '学情报告', icon: 'report', desc: '知识点掌握度、置信度与薄弱项', roles: ['STUDENT'] },
  { path: '/student/wrong-items', label: '错题本', icon: 'wrong', desc: '自动归集错题，可标记已掌握', roles: ['STUDENT'] },
  { path: '/student/practice', label: '我的练习', icon: 'practice', desc: '错题重练与分层练习', roles: ['STUDENT'] },
  { path: '/teacher/questions', label: '题库维护', icon: 'bank', desc: '五种题型录入、属性标注、批量导入', roles: ['TEACHER', 'RESEARCH_LEADER'] },
  { path: '/teacher/review', label: '题目审核', icon: 'review', desc: '审核通过后进入组卷池', roles: ['RESEARCH_LEADER'] },
  { path: '/teacher/papers', label: '自动组卷', icon: 'paper', desc: '约束配置、求解、缺口提示、微调', roles: ['TEACHER', 'RESEARCH_LEADER'] },
  { path: '/teacher/exams', label: '考试计划', icon: 'calendar', desc: '发布考试、试卷快照、成绩发布', roles: ['TEACHER', 'RESEARCH_LEADER', 'ACADEMIC_ADMIN'] },
  { path: '/teacher/class-report', label: '班级学情', icon: 'chart', desc: '平均掌握度、分布直方图、错误集中题目', roles: ['TEACHER', 'RESEARCH_LEADER', 'ACADEMIC_ADMIN', 'SYS_ADMIN'] },
  { path: '/teacher/layered-practice', label: '分层练习', icon: 'layers', desc: '系统建议分层、教师确认后生效', roles: ['TEACHER', 'RESEARCH_LEADER'] },
  { path: '/admin/statistics', label: '教务统计', icon: 'report', desc: '按班级、学科、知识点多维统计', roles: ['TEACHER', 'RESEARCH_LEADER', 'ACADEMIC_ADMIN', 'SYS_ADMIN'] },
  { path: '/admin/accounts', label: '组织与账号', icon: 'users', desc: '学校、年级、班级、账号、角色', roles: ['SYS_ADMIN', 'ACADEMIC_ADMIN', 'RESEARCH_LEADER', 'TEACHER'] },
  { path: '/admin/audit-logs', label: '操作审计', icon: 'shield', desc: '题目修改、成绩调整、导出等敏感操作', roles: ['SYS_ADMIN', 'ACADEMIC_ADMIN'] }
]

const entries = computed(() => all.filter((e) => auth.has(...e.roles)))
</script>

<style scoped>
.entry-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(100%,280px), 1fr)); gap: 12px; }
.entry {
  display: flex; gap: 14px; align-items: flex-start;
  border: 1px solid var(--border); border-radius: var(--radius);
  padding: 14px 16px; color: inherit; background: #fff;
  transition: border-color .15s, box-shadow .15s, transform .15s;
}
.entry:hover {
  border-color: var(--primary-soft-border);
  box-shadow: var(--shadow);
  color: inherit;
  transform: translateY(-1px);
}
.entry-icon {
  width: 40px; height: 40px; border-radius: 10px; flex-shrink: 0;
  background: var(--primary-soft); color: var(--primary);
  display: flex; align-items: center; justify-content: center;
}
.entry:hover .entry-icon { background: var(--primary); color: #fff; }
.entry-title { font-weight: 600; margin-bottom: 2px; }
.entry-desc { color: var(--muted); font-size: 12px; line-height: 1.55; }
.welcome, .next { display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 16px; margin-bottom: 22px; }
h2 { margin: 0 0 3px; font-size: 24px; }
h3 { margin: 6px 0; }
.metrics { display: grid; grid-template-columns: repeat(4,minmax(0,1fr)); margin-bottom: 20px; gap: 14px; }
.metric { padding: 18px 20px; background: white; border: 1px solid var(--border); border-radius: var(--radius); color: var(--text-secondary); }
.metric svg { color: var(--primary); }
.metric:hover { border-color: var(--primary); }
.metric strong { display: block; margin-top: 7px; font-size: 28px; line-height: 1.3; color: var(--text); }
.next { background: #e8f1ff; border-color: #ccdef8; }
@media(max-width: 850px) {
  .metrics { grid-template-columns: 1fr 1fr; gap: 10px; }
  .metric { padding: 14px; font-size: 13px; }
  .metric strong { font-size: 23px; }
}
</style>
