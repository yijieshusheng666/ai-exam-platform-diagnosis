<template>
  <div>
    <h2 class="page-title">学情报告</h2>
    <div v-if="error" class="alert error">{{ error }}</div>

    <div class="card">
      <div class="row mb8">
        <select v-model="examId" class="grow" style="max-width:320px" @change="load">
          <option value="">最近一次考试</option>
          <option v-for="e in exams" :key="e.id" :value="e.id">{{ e.title }}</option>
        </select>
        <button class="link-action" @click="load"><Icon name="refresh" :size="15" /> 刷新</button>
      </div>
      <div v-if="report && report.notice" class="alert warn">{{ report.notice }}</div>
    </div>

    <div v-if="report && report.items && report.items.length">
      <div class="card">
        <div class="card-title">知识点掌握度</div>
        <table>
          <thead>
            <tr>
              <th>知识点</th><th>掌握度</th><th>分级</th><th>置信度</th>
              <th>有效作答</th><th>平均用时</th><th>难度覆盖</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="it in report.items" :key="it.kpId">
              <td>{{ it.kpName }}</td>
              <td style="min-width:170px">
                <div class="row gap8">
                  <div class="bar grow" :class="barClass(it.level)">
                    <i :style="{ width: it.mastery + '%' }"></i>
                  </div>
                  <span class="nowrap">{{ it.mastery }}</span>
                </div>
              </td>
              <td><span class="tag" :class="tagOf(it.level)">{{ it.levelLabel }}</span></td>
              <td>
                <span class="tag" :class="it.confidence === 'LOW' ? 'warn' : ''">
                  {{ it.confidenceLabel }}
                </span>
              </td>
              <td>{{ it.questionCount }} 题</td>
              <td>{{ it.avgDurationSec }} 秒</td>
              <td>{{ it.difficultyCoverage }} 档</td>
            </tr>
          </tbody>
        </table>
      </div>

      <div class="card">
        <div class="card-title">薄弱项（按掌握度从低到高排序，未掌握排在首位）</div>
        <div v-if="!report.weakItems.length" class="muted">没有低于阈值的薄弱知识点</div>
        <table v-else>
          <thead><tr><th>排序</th><th>知识点</th><th>掌握度</th><th>分级</th></tr></thead>
          <tbody>
            <tr v-for="(w, i) in report.weakItems" :key="w.kpId">
              <td>{{ i + 1 }}</td>
              <td>{{ w.kpName }}</td>
              <td>{{ w.mastery }}</td>
              <td><span class="tag" :class="tagOf(w.level)">{{ w.levelLabel }}</span></td>
            </tr>
          </tbody>
        </table>
      </div>

      <div class="card">
        <div class="card-title">说明</div>
        <div class="muted small">
          掌握度由该知识点相关题目的得分率、作答用时与错误类型分布，结合题目难度加权得到（0-100）。
          掌握度分级：已掌握（80 以上）、基本掌握（60 至 80）、薄弱（40 至 60）、未掌握（40 以下）。
          作答题目少于三道或仅覆盖单一难度时置信度标为低，结论仅供参考。
          诊断结论用于辅助教学决策，不作为学生评价的唯一依据。
        </div>
      </div>
    </div>

    <div v-else-if="!loading" class="card"><EmptyState icon="report" text="暂无诊断数据" hint="成绩发布后系统会自动生成学情报告" /></div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import api from '@/api'
import { auth } from '@/stores/auth'
import Icon from '@/components/Icon.vue'
import EmptyState from '@/components/EmptyState.vue'

const exams = ref([])
const examId = ref(Number(useRoute().query.examId) || '')
const report = ref(null)
const loading = ref(false)
const error = ref('')

function tagOf(level) {
  return { MASTERED: 'success', BASIC: 'primary', WEAK: 'warn', NOT_MASTERED: 'danger' }[level] || ''
}
function barClass(level) {
  return { MASTERED: 'mastered', BASIC: 'basic', WEAK: 'weak', NOT_MASTERED: 'not' }[level] || ''
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    report.value = await api.get(`/diagnosis/student/${auth.state.user.id}`,
      { examId: examId.value || undefined })
  } catch (e) {
    error.value = e.message
    report.value = null
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  try {
    exams.value = (await api.get('/exams')).filter(e => e.scorePublished && e.sessionId)
  } catch (e) { /* 忽略 */ }
  load()
})
</script>
