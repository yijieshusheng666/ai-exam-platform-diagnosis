<template>
  <div>
    <h2 class="page-title">考试计划</h2>
    <div v-if="error" class="alert error">{{ error }}</div>
    <div v-if="msg" class="alert success">{{ msg }}</div>

    <div class="card">
      <div class="row mb8">
        <button class="primary" @click="creating = true"><Icon name="plus" :size="15" /> 创建考试计划</button>
        <button class="link-action" @click="refreshKey++; load()"><Icon name="refresh" :size="15" /> 刷新</button>
      </div>
      <EmptyState v-if="!list.length" icon="calendar" text="暂无考试计划"
        hint="点击「创建考试计划」发布第一场考试" />
      <table v-else>
        <thead>
          <tr><th>ID</th><th>考试</th><th>窗口</th><th>时长</th><th>参考班级</th><th>题目/总分</th><th>状态</th><th>成绩</th><th class="right">操作</th></tr>
        </thead>
        <tbody>
          <tr v-for="e in list" :key="e.id">
            <td>{{ e.id }}</td>
            <td>
              <div><strong>{{ e.title }}</strong></div>
              <div class="muted small">{{ e.paperTitle }}</div>
            </td>
            <td class="small nowrap">{{ e.startAt.replace('T', ' ').slice(0,16) }}<br />至 {{ e.endAt.replace('T', ' ').slice(0,16) }}</td>
            <td class="nowrap">{{ e.duration }} 分钟</td>
            <td class="small">{{ (e.classNames || []).join('、') }}</td>
            <td class="nowrap">{{ e.questionCount }} / {{ e.totalScore }}</td>
            <td><span class="tag" :class="tagOf(e.status)">{{ STATUS_LABEL[e.status] || e.status }}</span></td>
            <td>
              <span class="tag" :class="e.scorePublished ? 'success' : 'warn'">
                {{ e.scorePublished ? '已发布' : '未发布' }}
              </span>
            </td>
            <td class="right" style="min-width:180px"><div class="row gap8" style="justify-content:flex-end">
              <button class="small" @click="preview(e)">成绩预览</button>
              <button class="small" @click="$router.push(`/teacher/grading/${e.id}`)">阅卷</button>
              <button v-if="!e.scorePublished" class="small primary" @click="publish(e)">发布成绩</button>
              <button v-if="e.scorePublished && e.status === 'DIAGNOSED' && auth.has('ACADEMIC_ADMIN')" class="small" @click="archive(e)">归档</button>
              <button v-if="e.scorePublished && auth.has('ACADEMIC_ADMIN','RESEARCH_LEADER')" class="small" @click="exportScores(e)">导出</button></div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <ExamRequests v-if="auth.has('TEACHER','RESEARCH_LEADER')" :key="refreshKey" :exams="list" @processed="load" />
    <!-- 创建 -->
    <div v-if="creating" class="modal-backdrop" @click.self="creating = false">
      <div class="modal">
        <div class="modal-title">创建考试计划</div>
        <div v-if="error" class="alert error" role="alert">{{ error }}</div>
        <div v-if="!papers.length" class="alert warn">暂无可用试卷，请先由教师完成组卷。</div>
        <div class="alert info">发布前需通过完整性检查：总分、题型分值合计、标准答案、主观题评分要点。检查不通过不允许发布。</div>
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
          <button @click="creating = false">取消</button>
          <button class="primary" @click="create">创建并生成试卷快照</button>
        </div>
      </div>
    </div>

    <!-- 成绩预览 -->
    <div v-if="previewData" class="modal-backdrop" @click.self="previewData = null">
      <div class="modal">
        <div class="modal-title">成绩预览（教师确认发布前，学生不可见）</div>
        <div class="alert" :class="previewData.pendingGradingCount ? 'warn' : 'success'">
          会话 {{ previewData.sessionCount }} 个，待评分 {{ previewData.pendingGradingCount }} 题
        </div>
        <table>
          <thead><tr><th>学生</th><th>状态</th><th>交卷方式</th><th>总分</th><th>待评</th></tr></thead>
          <tbody>
            <tr v-for="r in previewData.rows" :key="r.sessionId">
              <td>{{ r.studentName }}</td>
              <td><span class="tag">{{ STATUS_LABEL[r.status] || r.status }}</span></td>
              <td>{{ r.submitType || '—' }}</td>
              <td>{{ r.totalScore ?? '—' }}</td>
              <td>{{ r.pendingCount }}</td>
            </tr>
          </tbody>
        </table>
        <div class="modal-footer"><button @click="previewData = null">关闭</button></div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import api from '@/api'
import { auth, STATUS_LABEL } from '@/stores/auth'
import Icon from '@/components/Icon.vue'
import ExamRequests from '@/components/ExamRequests.vue'
import EmptyState from '@/components/EmptyState.vue'

const list = ref([])
const refreshKey = ref(0)
const papers = ref([])
const classes = ref([])
const creating = ref(false)
const previewData = ref(null)
const error = ref('')
const msg = ref('')

const form = reactive({
  title: '', paperId: null, startAt: '', endAt: '', duration: 60,
  classIds: [], allowEarlySubmit: true, proctorEnabled: true
})

function tagOf(s) {
  return { PUBLISHED: 'primary', IN_PROGRESS: 'warn', GRADING: 'primary', DIAGNOSED: 'success', ARCHIVED: '' }[s] || ''
}

async function load() {
  try { list.value = await api.get('/exams') } catch (e) { error.value = e.message }
}

async function create() {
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
    msg.value = '考试已创建，试卷快照已生成'
    creating.value = false
    load()
  } catch (e) { error.value = e.message }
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
  try {
    papers.value = await api.get('/papers')
    classes.value = await api.get('/organizations/classes')
    if (papers.value.length) form.paperId = papers.value[0].id
  } catch (e) { error.value = e.message }
  load()
})
</script>
