<template>
  <div>
    <div class="page-head">
      <div><h2 class="page-title">考试计划</h2><div class="muted">共 {{ list.length }} 场考试 · 管理考试窗口、阅卷与成绩发布</div></div>
      <div class="row">
        <button @click="refreshKey++; load()">刷新</button>
        <button class="primary" @click="creating = true"><Icon name="plus" :size="16" /> 新建考试</button>
      </div>
    </div>
    <div v-if="error && !creating" class="alert error">{{ error }}</div>
    <div v-if="msg" class="alert success">{{ msg }}</div>

    <div v-if="!query.examId" class="tabs">
      <button v-for="name in ['全部','未开始','进行中','已结束','已出分']" :key="name" :class="{ active: filter === name }"
        class="tab" @click="filter = name; pageNo = 1">{{ name }}</button>
      <span class="grow"></span>
    </div>
    <div v-else class="mb16"><router-link to="/teacher/exams">查看全部考试 →</router-link></div>
    <div class="card list-panel">
      <EmptyState v-if="!matching.length" icon="calendar" text="暂无符合条件的考试计划"
        hint="切换考试状态，或点击「新建考试」发布考试" />
      <div v-else class="scroll-table">
      <table class="compact">
        <thead>
          <tr><th>考试名称</th><th>考试窗口</th><th>时长</th><th>班级</th><th>题量 / 总分</th><th>状态</th><th class="right">操作</th></tr>
        </thead>
        <tbody>
          <tr v-for="e in shown" :key="e.id">
            <td data-label="考试名称">
              <div><strong>{{ e.title }}</strong></div>
              <div class="muted small">#{{ e.id }} · {{ e.paperTitle }}</div>
            </td>
            <td data-label="考试窗口" class="small nowrap">{{ e.startAt.replace('T', ' ').slice(0,16) }}<br />至 {{ e.endAt.replace('T', ' ').slice(0,16) }}</td>
            <td data-label="时长" class="nowrap">{{ e.duration }} 分钟</td>
            <td data-label="班级">{{ e.classNames.join('、') }}</td>
            <td data-label="题量 / 总分" class="nowrap">{{ e.questionCount }} / {{ e.totalScore }}</td>
            <td data-label="状态">
              <span class="tag" :class="tagOf(e)">{{ e.status === 'ARCHIVED' ? '已归档' : state(e) }}</span>
              <div v-if="!e.scorePublished && e.status === 'GRADING'" class="muted small">阅卷中</div>
            </td>
            <td data-label="操作" class="right"><div class="row" style="justify-content:flex-end;gap:2px">
              <button class="link-action" @click="preview(e)">成绩预览</button>
              <button class="link-action" @click="$router.push(`/teacher/grading/${e.id}`)">阅卷</button>
              <button v-if="!e.scorePublished" class="link-action" @click="publish(e)">发布成绩</button>
              <button v-if="e.scorePublished && e.status === 'DIAGNOSED' && auth.has('ACADEMIC_ADMIN')" class="link-action" @click="archive(e)">归档</button>
              <button v-if="e.scorePublished && auth.has('ACADEMIC_ADMIN','RESEARCH_LEADER')" class="link-action" @click="exportScores(e)">导出</button></div>
            </td>
          </tr>
        </tbody>
      </table>
      </div>
      <PageBar :total="matching.length" :page="pageNo" :size="pageSize" @change="(n, size) => { pageNo = n; pageSize = size }" />
    </div>

    <ExamRequests id="requests" style="scroll-margin-top:96px" v-if="auth.has('TEACHER','RESEARCH_LEADER')" :key="refreshKey" :exams="list" @processed="load" />
    <!-- 创建 -->
    <ModalPanel v-if="creating" @close="closeCreate">
      <div class="modal-title">新建考试</div>
      <div v-if="error" class="alert error" role="alert">{{ error }}</div>
      <div v-if="!papers.length" class="alert warn">暂无可用试卷，请先由教师完成组卷。</div>
      <div class="alert info">发布时将核对各题分值、标准答案和主观题评分要点，并保存本场考试的试卷快照。</div>
      <div class="field"><label>考试标题</label><input v-model="form.title" /></div>
      <div class="field">
        <label>试卷</label>
        <select v-model="form.paperId">
          <option v-for="p in papers" :key="p.id" :value="p.id">#{{ p.id }} {{ p.title }}（{{ p.totalScore }} 分）</option>
        </select>
      </div>
      <div class="grid-2">
        <div class="field"><label>开始时间</label><input v-model="form.startAt" type="datetime-local" required /></div>
        <div class="field"><label>结束时间</label><input v-model="form.endAt" type="datetime-local" required /></div>
      </div>
      <div class="field"><label>作答时长（分钟，与考试窗口分离）</label><input v-model.number="form.duration" type="number" min="1" /></div>
      <div class="field">
        <label>参考班级</label>
        <div class="row">
          <label v-for="c in classes" :key="c.id" class="row gap8" style="width:auto">
            <input type="checkbox" style="width:auto" :value="c.id" v-model="form.classIds" /> {{ c.name }}
          </label>
        </div>
      </div>
      <div class="row">
        <label class="row gap8" style="width:auto"><input type="checkbox" style="width:auto" v-model="form.allowEarlySubmit" /> 允许提前交卷</label>
        <label class="row gap8" style="width:auto"><input type="checkbox" style="width:auto" v-model="form.proctorEnabled" /> 开启防作弊</label>
      </div>
      <div class="modal-footer">
        <button @click="closeCreate" :disabled="saving">取消</button>
        <button class="primary" @click="create" :disabled="saving">{{ saving ? '创建中…' : '创建并生成试卷快照' }}</button>
      </div>
    </ModalPanel>

    <!-- 成绩预览 -->
    <ModalPanel v-if="previewData" @close="previewData = null">
      <div class="modal-title">成绩预览（教师确认发布前，学生不可见）</div>
      <div class="alert" :class="previewData.pendingGradingCount ? 'warn' : 'success'">
        会话 {{ previewData.sessionCount }} 个，待评分 {{ previewData.pendingGradingCount }} 题
      </div>
      <table class="compact">
        <thead><tr><th>学生</th><th>状态</th><th>交卷方式</th><th>总分</th><th>待评</th></tr></thead>
        <tbody>
          <tr v-for="r in previewData.rows" :key="r.sessionId">
            <td data-label="学生">{{ r.studentName }}</td>
            <td data-label="状态"><span class="tag">{{ STATUS_LABEL[r.status] || r.status }}</span></td>
            <td data-label="交卷方式">{{ { AUTO: '自动交卷', MANUAL: '主动交卷' }[r.submitType] || '—' }}</td>
            <td data-label="总分">{{ r.totalScore ?? '—' }}</td>
            <td data-label="待评">{{ r.pendingCount }}</td>
          </tr>
        </tbody>
      </table>
      <div class="modal-footer"><button @click="previewData = null">关闭</button></div>
    </ModalPanel>
  </div>
</template>

<script setup>
import ModalPanel from '@/components/ModalPanel.vue'
import { useRouter, useRoute } from 'vue-router'
import { ref, reactive, onMounted, onUnmounted, computed, nextTick, watch } from 'vue'
import api from '@/api'
import { auth, STATUS_LABEL } from '@/stores/auth'
import PageBar from '@/components/PageBar.vue'
import Icon from '@/components/Icon.vue'
import ExamRequests from '@/components/ExamRequests.vue'
import EmptyState from '@/components/EmptyState.vue'

const list = ref([])
const refreshKey = ref(0)
const papers = ref([])
const classes = ref([])
const router = useRouter()
const route = useRoute()
const query = route.query
const creating = ref(query.create === '1')
const previewData = ref(null)
const error = ref('')
const msg = ref('')

const form = reactive({
  title: '', paperId: null, startAt: '', endAt: '', duration: 60,
  classIds: [], allowEarlySubmit: true, proctorEnabled: true
})

const now = ref(Date.now())
const clock = setInterval(() => { now.value = Date.now() }, 15000)
onUnmounted(() => clearInterval(clock))
const filter = ref('全部')
const pageNo = ref(1)
const pageSize = ref(5)
const matching = computed(() => list.value.filter(e =>
  (!query.examId || e.id === Number(query.examId)) && (filter.value === '全部' || filter.value === state(e))))
const shown = computed(() => matching.value.slice((pageNo.value - 1) * pageSize.value, pageNo.value * pageSize.value))
watch(matching, rows => { pageNo.value = Math.min(pageNo.value, Math.max(1, Math.ceil(rows.length / pageSize.value))) })

function state(e) {
  if (e.scorePublished) return '已出分'
  if (now.value < Date.parse(e.startAt)) return '未开始'
  return now.value < Date.parse(e.endAt) ? '进行中' : '已结束'
}
function tagOf(e) {
  return { 进行中: 'success', 未开始: 'warn', 已出分: 'primary' }[state(e)] || ''
}

async function load() {
  now.value = Date.now()
  error.value = ''
  try { list.value = await api.get('/exams') } catch (e) { error.value = e.message }
}

function closeCreate() {
  if (saving.value) return
  error.value = ''
  creating.value = false
  if (query.create) router.replace('/teacher/exams')
}

const saving = ref(false)
async function create() {
  if (saving.value) return
  saving.value = true
  error.value = ''
  try {
    if (!form.title.trim() || !form.paperId || !form.classIds.length || !form.startAt || !form.endAt) {
      throw new Error('请填写标题、试卷、起止时间并选择参考班级')
    }
    const body = {
      ...form,
      startAt: form.startAt, endAt: form.endAt
    }
    await api.post('/exams', body)
    if (query.examId || query.create) return router.replace('/teacher/exams')
    filter.value = '全部'
    pageNo.value = 1
    msg.value = '考试已创建，试卷快照已生成'
    creating.value = false
    Object.assign(form, { title: '', startAt: '', endAt: '', classIds: [] })
    load()
  } catch (e) { error.value = e.message }
  finally { saving.value = false }
}

async function preview(e) {
  try { previewData.value = await api.get(`/exams/${e.id}/score-preview`) } catch (err) { error.value = err.message }
}

async function publish(e) {
  if (!window.confirm('发布后将关闭考试入口，未入场的学生不能再开始作答。成绩将对学生可见，并启动学情诊断。确认发布？')) return
  try {
    const r = await api.post(`/exams/${e.id}/publish-scores`)
    msg.value = r.note || '成绩已发布'
    load()
  } catch (err) { error.value = err.message }
}

async function archive(e) {
  if (!window.confirm('归档后成绩锁定不可修改。确认归档？')) return
  try { await api.post(`/statistics/exams/${e.id}/archive`); msg.value = '已归档'; load() }
  catch (err) { error.value = err.message }
}

async function exportScores(e) {
  if (!window.confirm('导出成绩需二次确认，并会记录审计日志。确认导出？')) return
  try {
    const rows = await api.get(`/statistics/exams/${e.id}/export`, { confirmed: true })
    const quote = v => '"' + String(v ?? '').replace(/^[=+@\-\t\r]/, "'$&").replaceAll('"', '""') + '"'
    const csv = ['学生ID,姓名,状态,交卷方式,总分']
      .concat(rows.map((r) => [r.studentId, r.studentName, r.status, r.submitType, r.totalScore].map(quote).join(',')))
      .join('\n')
    const blob = new Blob(['\uFEFF' + csv], { type: 'text/csv;charset=utf-8' })
    const a = document.createElement('a')
    a.href = URL.createObjectURL(blob)
    a.download = `成绩导出_考试${e.id}.csv`
    a.click()
    URL.revokeObjectURL(a.href)
    msg.value = `已导出 ${rows.length} 条成绩，并记录审计日志`
  } catch (err) { error.value = err.message }
}

onMounted(async () => {
  await load()
  try {
    papers.value = await api.get('/papers')
    classes.value = await api.get('/organizations/classes')
    if (papers.value.length) form.paperId = papers.value[0].id
  } catch (e) { error.value = e.message }
  await nextTick()
  if (route.hash === '#requests') document.getElementById('requests')?.scrollIntoView()
})
</script>
