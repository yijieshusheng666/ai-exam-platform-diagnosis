<template>
  <div>
    <div class="page-head">
      <div>
        <h2 class="page-title">班级学情</h2>
        <div class="muted">{{ exams.find(e => e.id === report?.examId)?.title || '按班级和考试查看诊断结果' }}</div>
      </div>
      <div class="row filters">
        <select v-model="classId" aria-label="班级" @change="examId = ''; load()">
          <option v-for="c in classes" :key="c.id" :value="c.id">{{ c.name }}</option>
        </select>
        <select v-model="examId" aria-label="考试" @change="load">
          <option value="">最近一次考试</option>
          <option v-for="e in exams.filter(e => e.classIds.includes(classId))" :key="e.id" :value="e.id">{{ e.title }}</option>
        </select>
        <button @click="load">刷新</button>
      </div>
    </div>
    <div v-if="error" class="alert error">{{ error }}</div>
    <div v-else-if="loading" role="status">正在读取诊断结果…</div>
    <div v-else-if="!report?.diagnosedStudentCount" class="card">
      <EmptyState icon="chart" text="暂无班级诊断数据" hint="请选择有成绩的班级和考试" />
    </div>
    <div v-else>
      <div class="metrics">
        <div class="metric card"><span>已诊断人数</span><strong>{{ report.diagnosedStudentCount }} 人</strong><small>班级共 {{ report.studentCount }} 人</small></div>
        <div class="metric card"><span>班级平均掌握度</span><strong>{{ percent(report.gradeCompare.classAvgMastery) }}</strong><small>覆盖 {{ report.knowledgePoints.length }} 个知识点</small></div>
        <div class="metric card"><span>年级平均掌握度</span><strong>{{ percent(report.gradeCompare.gradeAvgMastery) }}</strong><small>班级与年级相差 {{ report.gradeCompare.diff ?? '—' }} 个百分点</small></div>
        <div class="metric card"><span>高频错题</span><strong>{{ report.errorConcentratedQuestions.length }} 道</strong><small>按本次考试统计</small></div>
      </div>
      <div class="overview">
      <div class="card">
        <div class="card-title">知识点平均掌握度</div>
        <div class="scroll-table">
        <table class="compact">
          <thead><tr><th>知识点</th><th>平均掌握度</th><th>学生数</th><th>低置信人数</th></tr></thead>
          <tbody>
            <tr v-for="k in report.knowledgePoints" :key="k.kpId">
              <td data-label="知识点">{{ k.kpName }}</td>
              <td data-label="平均掌握度" style="min-width:180px">
                <div class="row gap8">
                  <div class="bar grow" :class="barOf(k.avgMastery)"><i :style="{ width: k.avgMastery + '%' }"></i></div>
                  <span class="nowrap">{{ k.avgMastery }}%</span>
                </div>
              </td>
              <td data-label="学生数">{{ k.studentCount }}</td>
              <td data-label="低置信人数">{{ k.lowConfidenceCount }}</td>
            </tr>
          </tbody>
        </table>
        </div>
      </div>
        <div class="card">
          <div class="card-title">掌握度分布</div>
          <div v-for="(v, k) in report.masteryHistogram" :key="k" class="distribution">
            <span>{{ MASTERY_LABEL[k] }}</span>
            <div class="bar grow" :class="barOfLevel(k)"><i :style="{ width: pct(v) + '%' }"></i></div>
            <span class="nowrap">{{ v }} 人次</span>
          </div>
          <p class="muted small">每名学生在每个知识点上计一次。置信度较低时，建议结合后续测验判断掌握情况。</p>
        </div>
      </div>

      <div class="card mt16">
        <div class="card-title">错误集中的题目清单</div>
        <EmptyState v-if="!report.errorConcentratedQuestions.length" icon="chart" text="暂无错题数据" />
        <table class="compact" v-else>
          <thead><tr><th>题号</th><th>题干</th><th>作答人数</th><th>错误人数</th><th>错误率</th></tr></thead>
          <tbody>
            <tr v-for="q in report.errorConcentratedQuestions" :key="q.questionId">
              <td data-label="题号">{{ q.questionId }}</td>
              <td data-label="题干" style="max-width:420px"><div class="stem small">{{ q.stem }}</div></td>
              <td data-label="作答人数">{{ q.answerCount }}</td>
              <td data-label="错误人数">{{ q.wrongCount }}</td>
              <td data-label="错误率"><span class="tag" :class="q.errorRate >= 0.6 ? 'danger' : q.errorRate >= 0.3 ? 'warn' : 'success'">
                {{ (q.errorRate * 100).toFixed(1) }}%
              </span></td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</template>

<script setup>
import { useRoute } from 'vue-router'
import { ref, onMounted } from 'vue'
import api from '@/api'
import { MASTERY_LABEL } from '@/stores/auth'
import EmptyState from '@/components/EmptyState.vue'

const classes = ref([])
const exams = ref([])
const classId = ref(null)
const query = useRoute().query
const examId = ref(Number(query.examId) || '')
const report = ref(null)
const error = ref('')
const loading = ref(true)
const percent = n => n == null ? '—' : n + '%'

function barOf(v) {
  return v >= 80 ? 'mastered' : v >= 60 ? 'basic' : v >= 40 ? 'weak' : 'not'
}
function barOfLevel(k) {
  return { MASTERED: 'mastered', BASIC: 'basic', WEAK: 'weak', NOT_MASTERED: 'not' }[k] || ''
}
function pct(v) {
  const total = Object.values(report.value.masteryHistogram).reduce((a, b) => a + b, 0) || 1
  return (v / total) * 100
}

let request = 0
async function load() {
  const id = ++request
  error.value = ''
  loading.value = true
  try {
    if (!classId.value) return
    const result = await api.get(`/diagnosis/class/${classId.value}`, { examId: examId.value || undefined })
    if (id === request) report.value = result
  } catch (e) { if (id === request) error.value = e.message }
  finally { if (id === request) loading.value = false }
}

onMounted(async () => {
  try {
    classes.value = await api.get('/organizations/classes')
    exams.value = await api.get('/exams')
    classId.value = classes.value.find(c => c.id === Number(query.classId))?.id || classes.value[0]?.id
    load()
  } catch (e) { error.value = e.message }
})
</script>

<style scoped>
.distribution { display: grid; grid-template-columns: 76px 1fr 64px; gap: 8px; align-items: center; margin: 22px 0; }
.distribution span:last-child { text-align: right; }
.bar { height: 10px; border-radius: 8px; }
.bar.grow { min-width: 68px; }
</style>
