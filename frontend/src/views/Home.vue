<template>
  <div>
    <div class="page-head">
      <div><h2 class="page-title">工作台</h2><div class="muted">{{ date }}</div></div>
      <button v-if="canPlan" class="primary" @click="$router.push('/teacher/exams?create=1')"><Icon name="plus" :size="16" /> 新建考试</button>
      <button v-else class="primary" @click="$router.push(examPath)">{{ student ? '我的考试' : '教务统计' }}</button>
    </div>
    <div v-if="error" class="alert error" role="alert">{{ error }} <button @click="load">重试</button></div>
    <div v-else-if="loading" role="status">正在读取工作台…</div>
    <template v-else>
      <div class="metrics">
        <router-link v-for="m in metrics" :key="m.label" :to="m.to" class="metric card">
          <span>{{ m.label }}</span><strong>{{ m.value.toLocaleString() }}</strong><small>{{ m.note }}</small>
        </router-link>
      </div>
      <div class="overview">
        <section class="card">
          <h3 class="card-title">近期考试计划</h3>
          <div class="scroll-table" v-if="rows.length">
            <table class="compact">
              <thead><tr><th>考试名称</th><th>{{ student ? '开始时间' : '班级' }}</th><th>状态</th><th>{{ student ? '成绩' : '交卷进度' }}</th><th>操作</th></tr></thead>
              <tbody>
                <tr v-for="e in rows" :key="e.id">
                  <td data-label="考试名称"><div class="cut" :title="e.title">{{ e.title }}</div></td>
                  <td :data-label="student ? '开始时间' : '班级'"><div class="cut classes" :title="e.classNames.join('、')">{{ student ? e.startAt.slice(5,16).replace('T',' ') : e.classNames.join('、') }}</div></td>
                  <td data-label="状态"><span class="tag" :class="e.tone">{{ e.state }}</span></td>
                  <td data-label="成绩" v-if="student">{{ e.myScore ?? '—' }}</td>
                  <td data-label="交卷进度" v-else>
                    <div class="progress" :title="e.submittedCount + ' / ' + e.sessionCount + ' 人已交卷'">
                      <div class="bar"><i :style="{ width: e.percent + '%' }"></i></div>{{ e.percent }}%
                    </div>
                  </td>
                  <td data-label="操作" class="nowrap"><router-link :to="e.to">{{ e.action }}</router-link></td>
                </tr>
              </tbody>
            </table>
          </div>
          <EmptyState v-else icon="calendar" text="暂无考试计划" />
        </section>
        <section class="card tasks">
          <h3 class="card-title">{{ student ? '学习提醒' : '待办与审核' }} <span class="tag">{{ tasks.length }}</span></h3>
          <router-link v-for="t in tasks" :key="t.title" :to="t.to" class="task">
            <div><b>{{ t.title }}</b><div class="muted small">{{ t.note }}</div></div>
            <span>{{ t.action }} →</span>
          </router-link>
          <p v-if="!tasks.length" class="muted">目前没有待处理事项</p>
          <router-link class="brief" :to="student ? '/student/report' : '/teacher/class-report'">
            <div>
              <b>学情诊断简报</b>
              <template v-if="points.length">
                <div>覆盖 {{ points.length }} 个知识点</div>
                <div>掌握度最低项 · {{ points[0].kpName }} {{ points[0].value }}%</div>
              </template>
              <div v-else>暂无已生成的知识点诊断</div>
            </div>
            <div class="spark" aria-hidden="true"><i v-for="p in points.slice(0,9)" :key="p.kpId" :style="{ height: p.value + '%' }"></i></div>
          </router-link>
        </section>
      </div>
      <details v-if="model" class="muted small" style="margin-top:32px"><summary>辅助评分与诊断说明</summary>{{ model }} 学情诊断仅供学习与教学参考。</details>
    </template>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import api from '@/api'
import Icon from '@/components/Icon.vue'
import EmptyState from '@/components/EmptyState.vue'
import { auth } from '@/stores/auth'

const today = new Date()
const date = today.toLocaleDateString('zh-CN', { dateStyle: 'long' }) + ' · ' + today.toLocaleDateString('zh-CN', { weekday: 'long' })
const student = auth.has('STUDENT')
const teacher = auth.has('TEACHER', 'RESEARCH_LEADER')
const canPlan = teacher || auth.has('ACADEMIC_ADMIN')
const examPath = student ? '/student/exams' : canPlan ? '/teacher/exams' : '/admin/statistics'
const loading = ref(true)
const error = ref('')
const metrics = ref([])
const tasks = ref([])
const rows = ref([])
const points = ref([])
const model = ref('')

function examRow(e, stat = {}) {
  const now = Date.now()
  const active = e.sessionStatus === 'IN_PROGRESS' && Date.parse(e.sessionDeadlineAt) > now
  const open = !e.scorePublished && !e.sessionId && Date.parse(e.startAt) <= now && Date.parse(e.endAt) > now
  const ready = active || open
  const state = e.status === 'ARCHIVED' ? '已归档' : e.scorePublished ? '已出分'
    : active ? '作答中' : open ? (student ? '可作答' : '进行中') : now < Date.parse(e.startAt) ? '未开始'
    : student ? (e.sessionId ? '已交卷' : '已结束') : stat.pendingCount ? '阅卷中' : '已结束'
  const report = student ? '/student/report?examId=' + e.id : '/teacher/class-report?examId=' + e.id + '&classId=' + e.classIds[0]
  const graded = student ? e.myScore != null : e.scorePublished
  const grade = teacher && stat.pendingCount > 0
  return {
    ...e, ...stat, state, ready, active,
    percent: stat.sessionCount ? Math.round(stat.submittedCount / stat.sessionCount * 100) : 0,
    tone: ready ? 'success' : state === '未开始' ? 'warn' : grade ? 'primary' : '',
    action: active ? '继续作答' : graded ? '查看诊断报告' : grade ? '去阅卷' : '查看详情',
    to: active ? '/student/exams/' + e.id + '/take' : graded ? report : grade ? '/teacher/grading/' + e.id : examPath + '?examId=' + e.id
  }
}

async function load() {
  loading.value = true
  error.value = ''
  metrics.value = []
  tasks.value = []
  const add = (label, value, note, to) => metrics.value.push({ label, value, note, to })
  const task = (title, note, action, to) => tasks.value.push({ title, note, action, to })
  try {
    const [config, list, stat] = await Promise.all([api.get('/auth/config'), api.get('/exams'), student ? null : api.get('/statistics')])
    model.value = { local: '当前使用本地关键词规则辅助评分。', none: '当前由教师人工评阅主观题。', remote: '当前已配置远程模型，建议分需教师确认。' }[config.modelProvider]
    const byId = new Map(stat?.byExam.map(s => [s.examId, s]))
    const exams = list.map(e => examRow(e, byId.get(e.id))).sort((a,b) =>
      Number(b.ready) - Number(a.ready) || Math.abs(Date.parse(a.startAt) - Date.now()) - Math.abs(Date.parse(b.startAt) - Date.now()))
    rows.value = exams.slice(0,4)
    const ready = exams.filter(e => e.ready)
    if (student) {
      const [wrong, practice, report] = await Promise.all([api.get('/wrong-items'), api.get('/practice'), api.get('/diagnosis/student/' + auth.user.id)])
      points.value = report.items.map(p => ({ ...p, value: p.mastery })).sort((a,b) => a.value - b.value)
      add('可作答考试', ready.length, '共 ' + exams.length + ' 场考试', examPath)
      add('已出分考试', exams.filter(e => e.myScore != null).length, '查看学情诊断', '/student/report')
      add('待巩固错题', wrong.pendingCount, '共收录 ' + wrong.total + ' 道', '/student/wrong-items')
      add('练习总数', practice.length, '错题重练与分层练习', '/student/practice')
      if (ready.length) task('可作答考试 · ' + ready.length + ' 场', ready[0].title, '去查看', examPath)
      if (wrong.pendingCount) task('巩固错题 · ' + wrong.pendingCount + ' 道', '标记已掌握的题目', '去巩固', '/student/wrong-items')
      if (report.weakItems.length) task('薄弱知识点 · ' + report.weakItems.length + ' 项', '查看掌握度分析', '去查看', '/student/report')
    } else {
      points.value = stat.byKnowledgePoint.map(p => ({ ...p, value: p.avgMastery }))
      const pending = stat.byExam.filter(s => s.pendingCount)
      const month = exams.filter(e => e.scorePublished && e.scoreCount &&
        new Date(e.startAt).getMonth() === today.getMonth() && new Date(e.startAt).getFullYear() === today.getFullYear())
      const count = month.reduce((n,e) => n + e.scoreCount, 0)
      add('进行中考试', ready.length, '共 ' + exams.length + ' 场考试', examPath)
      add('待阅题目', pending.reduce((n,s) => n + s.pendingCount, 0), '涉及 ' + pending.length + ' 场考试', examPath)
      if (teacher) {
        const [bank, drafts, makeup, reviews, queue] = await Promise.all([
          api.get('/questions', { pageSize: 1 }), api.get('/questions', { status: 'DRAFT', pageSize: 1 }),
          api.get('/makeup-requests', { status: 'PENDING' }), api.get('/score-reviews', { status: 'PENDING' }),
          auth.has('RESEARCH_LEADER') ? api.get('/questions', { status: 'PENDING_REVIEW', pageSize: 1 }) : null
        ])
        add('题库总题量', bank.total, '其中草稿 ' + drafts.total + ' 道', '/teacher/questions')
        if (makeup.length) task('超时补交申请 · ' + makeup.length + ' 份', '待核对作答记录', '去审批', examPath + '#requests')
        if (reviews.length) task('成绩复核申请 · ' + reviews.length + ' 份', '待核对原始评分', '去查看', examPath + '#requests')
        if (queue?.total) task('待审核试题 · ' + queue.total + ' 道', '题目审核', '去审核', '/teacher/review')
        else if (drafts.total) task('草稿试题 · ' + drafts.total + ' 道', '题库维护', '去查看', '/teacher/questions?status=DRAFT')
      } else {
        const users = await api.get('/users', { pageSize: 1 })
        add('账号总数', users.total, '查看组织与账号', '/admin/accounts')
      }
      const avg = count ? month.reduce((n,e) => n + e.avgScore * e.scoreCount, 0) / count : 0
      add('本月平均分', count ? avg.toFixed(1) : '—', '本月开考 · 已出分 ' + count + ' 份', '/admin/statistics')
      if (pending.length && teacher) task('待阅考试 · ' + pending.length + ' 场', pending[0].title, '去阅卷', '/teacher/grading/' + pending[0].examId)
    }
  } catch (e) { error.value = e.message }
  finally { loading.value = false }
}
onMounted(load)
</script>

<style scoped>
.card-title { margin-bottom: 14px; }
table { min-width: 570px; }
th { font-size: 12px; }
td { height: 50px; }
td a { font-size: 13px; }
.cut { max-width: 155px; white-space: nowrap; text-overflow: ellipsis; overflow: hidden; }
.classes { max-width: 102px; }
.progress { display: flex; align-items: center; gap: 8px; font-size: 12px; color: var(--muted); }
.bar { width: 82px; height: 8px; border-radius: 6px; }
.tasks { display: flex; flex-direction: column; }
.tasks .card-title { margin-bottom: 4px; }
.task, .brief { display: flex; align-items: center; justify-content: space-between; gap: 10px; }
.task { border-bottom: 1px solid var(--border); padding: 13px 0; color: inherit; }
.task span { flex: none; font-size: 12px; color: var(--primary); }
.task:hover b { text-decoration: underline; }
.brief { margin-top: auto; background: var(--panel-soft); border-radius: 8px; padding: 12px; font-size: 12px; color: var(--text-secondary); }
.brief b { color: var(--text); display: block; font-size: 14px; margin-bottom: 3px; }
.spark { display: flex; align-items: end; height: 38px; gap: 3px; align-self: end; }
.spark i { background: var(--border); min-height: 2px; width: 6px; }
.spark i:nth-child(3n), .spark i:last-child { background: var(--primary); }
summary { cursor: pointer; }
@media(max-width:700px) { table.compact { min-width: 0; } .cut { max-width: 100%; } td { height: auto; } }
</style>
