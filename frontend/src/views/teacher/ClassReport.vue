<template>
  <div>
    <h2 class="page-title">班级学情</h2>
    <div v-if="error" class="alert error">{{ error }}</div>

    <div class="card">
      <div class="row mb8">
        <select v-model="classId" class="grow" style="max-width:220px" @change="load">
          <option v-for="c in classes" :key="c.id" :value="c.id">{{ c.name }}</option>
        </select>
        <select v-model="examId" class="grow" style="max-width:320px" @change="load">
          <option value="">最近一次考试</option>
          <option v-for="e in exams" :key="e.id" :value="e.id">{{ e.title }}</option>
        </select>
        <button class="link-action" @click="load"><Icon name="refresh" :size="15" /> 刷新</button>
      </div>
      <div v-if="report" class="row">
        <span class="tag">学生 {{ report.studentCount }} 人</span>
        <span class="tag">已诊断 {{ report.diagnosedStudentCount }} 人</span>
      </div>
    </div>

    <div v-if="report">
      <div class="card">
        <div class="card-title">知识点平均掌握度</div>
        <table>
          <thead><tr><th>知识点</th><th>平均掌握度</th><th>学生数</th><th>低置信人数</th></tr></thead>
          <tbody>
            <tr v-for="k in report.knowledgePoints" :key="k.kpId">
              <td>{{ k.kpName }}</td>
              <td style="min-width:180px">
                <div class="row gap8">
                  <div class="bar grow" :class="barOf(k.avgMastery)"><i :style="{ width: k.avgMastery + '%' }"></i></div>
                  <span class="nowrap">{{ k.avgMastery }}</span>
                </div>
              </td>
              <td>{{ k.studentCount }}</td>
              <td>{{ k.lowConfidenceCount }}</td>
            </tr>
          </tbody>
        </table>
      </div>

      <div class="grid-2">
        <div class="card">
          <div class="card-title">掌握度分布直方图</div>
          <div v-for="(v, k) in report.masteryHistogram" :key="k" class="row mb8">
            <span style="width:90px">{{ MASTERY_LABEL[k] }}</span>
            <div class="bar grow" :class="barOfLevel(k)"><i :style="{ width: pct(v) + '%' }"></i></div>
            <span class="nowrap" style="width:60px;text-align:right">{{ v }} 人次</span>
          </div>
        </div>

        <div class="card">
          <div class="card-title">与年级均值对比</div>
          <div v-if="report.gradeCompare && report.gradeCompare.classAvgMastery !== undefined">
            <div class="grid-4">
              <div class="stat"><div class="label">班级平均掌握度</div><div class="value">{{ report.gradeCompare.classAvgMastery }}</div></div>
              <div class="stat"><div class="label">年级平均掌握度</div><div class="value">{{ report.gradeCompare.gradeAvgMastery }}</div></div>
              <div class="stat"><div class="label">差值</div>
                <div class="value" :style="{ color: report.gradeCompare.diff >= 0 ? 'var(--success)' : 'var(--danger)' }">
                  {{ report.gradeCompare.diff }}
                </div>
              </div>
            </div>
          </div>
          <div v-else class="muted">暂无年级对比数据</div>
        </div>
      </div>

      <div class="card">
        <div class="card-title">错误集中的题目清单</div>
        <EmptyState v-if="!report.errorConcentratedQuestions.length" icon="chart" text="暂无错题数据" />
        <table v-else>
          <thead><tr><th>题号</th><th>题干</th><th>作答人数</th><th>错误人数</th><th>错误率</th></tr></thead>
          <tbody>
            <tr v-for="q in report.errorConcentratedQuestions" :key="q.questionId">
              <td>{{ q.questionId }}</td>
              <td style="max-width:420px"><div class="stem small">{{ q.stem }}</div></td>
              <td>{{ q.answerCount }}</td>
              <td>{{ q.wrongCount }}</td>
              <td><span class="tag" :class="q.errorRate >= 0.6 ? 'danger' : q.errorRate >= 0.3 ? 'warn' : 'success'">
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
import { ref, onMounted } from 'vue'
import api from '@/api'
import { MASTERY_LABEL } from '@/stores/auth'
import Icon from '@/components/Icon.vue'
import EmptyState from '@/components/EmptyState.vue'

const classes = ref([])
const exams = ref([])
const classId = ref(null)
const examId = ref('')
const report = ref(null)
const error = ref('')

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

async function load() {
  error.value = ''
  if (!classId.value) return
  try {
    report.value = await api.get(`/diagnosis/class/${classId.value}`, { examId: examId.value || undefined })
  } catch (e) { error.value = e.message; report.value = null }
}

onMounted(async () => {
  try {
    classes.value = await api.get('/organizations/classes')
    exams.value = await api.get('/exams')
    classId.value = classes.value[0]?.id
    load()
  } catch (e) { error.value = e.message }
})
</script>
