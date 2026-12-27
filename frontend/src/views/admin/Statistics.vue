<template>
  <div>
    <div class="page-head">
      <div><h2 class="page-title">教务统计</h2><div class="muted">按考试和班级查看成绩与交卷情况</div></div>
      <div class="row filters">
        <select v-model="examId" aria-label="考试" @change="load">
          <option value="">全部考试</option>
          <option v-for="e in exams" :key="e.id" :value="e.id">{{ e.title }}</option>
        </select>
        <select v-model="classId" aria-label="班级" @change="load">
          <option value="">全部班级</option>
          <option v-for="c in classes" :key="c.id" :value="c.id">{{ c.name }}</option>
        </select>
        <button @click="load">刷新</button>
      </div>
    </div>
    <div v-if="error" class="alert error">{{ error }}</div>
    <div v-else-if="loading" role="status">正在统计…</div>
    <div v-else-if="!stat?.examCount" class="card"><EmptyState icon="report" text="暂无符合条件的考试" hint="可切换考试或班级" /></div>
    <div v-else>
      <div class="metrics">
        <div class="metric card"><span>考试场次</span><strong>{{ stat.examCount }}</strong><small>已发布成绩 {{ stat.byExam.filter(e => e.scorePublished).length }} 场</small></div>
        <div class="metric card"><span>入场人次</span><strong>{{ stat.sessionCount }}</strong><small>来自 {{ stat.byClass.length }} 个班级</small></div>
        <div class="metric card"><span>已交卷</span><strong>{{ submitted }} 份</strong><small>交卷率 {{ stat.sessionCount ? Math.round(100 * submitted / stat.sessionCount) + '%' : '—' }}</small></div>
        <div class="metric card"><span>待阅题目</span><strong>{{ stat.byExam.reduce((n,e) => n + e.pendingCount, 0) }}</strong><small>涉及 {{ stat.byExam.filter(e => e.pendingCount).length }} 场考试</small></div>
      </div>
      <div class="grid-2 stat-blocks">
        <div class="card">
          <div class="card-title">班级成绩</div>
          <div v-if="!stat.byClass.length" class="muted">暂无统计数据</div>
          <table class="compact" v-else>
            <thead><tr><th>班级</th><th>入场</th><th>交卷</th><th>平均分</th><th>最高</th><th>最低</th></tr></thead>
            <tbody>
              <tr v-for="r in stat.byClass" :key="r.id">
                <td data-label="班级">{{ r.name }}</td><td data-label="入场">{{ r.sessionCount }}</td><td data-label="交卷">{{ r.submittedCount }}</td>
                <td data-label="平均分">{{ r.avgScore }}</td><td data-label="最高">{{ r.maxScore }}</td><td data-label="最低">{{ r.minScore }}</td>
              </tr>
            </tbody>
          </table>
        </div>

        <div class="card">
          <div class="card-title">学科成绩</div>
          <div v-if="!stat.bySubject.length" class="muted">暂无统计数据</div>
          <table class="compact" v-else>
            <thead><tr><th>学科</th><th>入场</th><th>交卷</th><th>平均分</th></tr></thead>
            <tbody>
              <tr v-for="r in stat.bySubject" :key="r.id">
                <td data-label="学科">{{ r.name }}</td><td data-label="入场">{{ r.sessionCount }}</td><td data-label="交卷">{{ r.submittedCount }}</td><td data-label="平均分">{{ r.avgScore }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <div class="card">
        <div class="card-title">知识点掌握度</div>
        <div v-if="!stat.byKnowledgePoint.length" class="muted">暂无统计数据</div>
          <table class="compact" v-else>
            <thead><tr><th>知识点</th><th>学生数</th><th>平均掌握度</th><th>低置信人数</th></tr></thead>
          <tbody>
            <tr v-for="r in stat.byKnowledgePoint" :key="r.kpId">
              <td data-label="知识点">{{ r.kpName }}</td><td data-label="学生数">{{ r.studentCount }}</td>
              <td data-label="平均掌握度">{{ r.avgMastery }}%</td><td data-label="低置信人数">{{ r.lowConfidenceCount }}</td>
            </tr>
          </tbody>
        </table>
      </div>

      <div class="card">
        <div class="card-title">考试成绩</div>
        <table class="compact">
          <thead><tr><th>考试</th><th>状态</th><th>入场</th><th>交卷</th><th>平均分</th></tr></thead>
          <tbody>
            <tr v-for="r in stat.byExam" :key="r.examId">
              <td data-label="考试">{{ r.title }}</td>
              <td data-label="状态"><span class="tag">{{ STATUS_LABEL[r.status] || r.status }}</span></td>
              <td data-label="入场">{{ r.sessionCount }}</td><td data-label="交卷">{{ r.submittedCount }}</td><td data-label="平均分">{{ r.avgScore }}</td>
            </tr>
          </tbody>
        </table>
      </div>

      <div class="grid-2 stat-blocks">
        <div class="card">
          <div class="card-title">分数段分布（百分制）</div>
          <div v-for="(v, k) in stat.scoreBands" :key="k" class="row mb8">
            <span style="width:80px">{{ k }}</span>
            <div class="bar grow"><i :style="{ width: bandPct(v, stat.scoreBands) + '%' }"></i></div>
            <span class="nowrap" style="width:50px;text-align:right">{{ v }} 份</span>
          </div>
        </div>
        <div class="card">
          <div class="card-title">提交方式分布</div>
          <div v-for="(v, k) in stat.submitTypes" :key="k" class="row mb8">
            <span style="width:100px">{{ { AUTO: '自动交卷', MANUAL: '主动交卷' }[k] || k }}</span>
            <div class="bar grow"><i :style="{ width: bandPct(v, stat.submitTypes) + '%' }"></i></div>
            <span class="nowrap" style="width:50px;text-align:right">{{ v }} 份</span>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { useRoute } from 'vue-router'
import { ref, onMounted, computed } from 'vue'
import api from '@/api'
import { STATUS_LABEL } from '@/stores/auth'
import EmptyState from '@/components/EmptyState.vue'

const exams = ref([])
const classes = ref([])
const query = useRoute().query
const examId = ref(Number(query.examId) || '')
const classId = ref('')
const stat = ref(null)
const error = ref('')

const submitted = computed(() => stat.value.byExam.reduce((n,e) => n + e.submittedCount, 0))
const loading = ref(true)
function bandPct(v, group) {
  const total = Object.values(group).reduce((n,v) => n + v, 0)
  return total ? (v / total) * 100 : 0
}

let request = 0
async function load() {
  const id = ++request
  loading.value = true
  error.value = ''
  try {
    const data = await api.get('/statistics', {
      examId: examId.value || undefined, classId: classId.value || undefined
    })
    if (id === request) stat.value = data
  } catch (e) { if (id === request) error.value = e.message }
  finally { if (id === request) loading.value = false }
}

onMounted(async () => {
  try {
    exams.value = await api.get('/exams')
    classes.value = await api.get('/organizations/classes')
    await load()
  } catch (e) { error.value = e.message }
})
</script>

<style scoped>
.stat-blocks { grid-template-columns: minmax(0,1.3fr) minmax(0,1fr); }
.bar.grow { min-width: 70px; }
@media(max-width:1100px) { .stat-blocks { grid-template-columns: minmax(0,1fr); gap: 0; } }
</style>
