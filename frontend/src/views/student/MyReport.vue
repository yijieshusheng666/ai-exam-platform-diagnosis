<template>
  <div class="report">
    <div class="page-head">
      <div class="title">
        <h2 class="page-title">学情报告</h2>
        <div v-if="exam" class="print-info">{{ auth.user.realName }} · {{ exam.title }} · {{ date(exam.startAt) }}</div>
        <select v-if="exams.length" v-model="examId" aria-label="选择考试" :disabled="loading || starting" @change="load">
          <option v-for="e in exams" :key="e.id" :value="e.id">{{ e.title }} · {{ date(e.startAt) }}</option>
        </select>
        <div v-else class="muted">按考试查看得分和知识点掌握情况</div>
      </div>
      <div v-if="items.length" class="row actions">
        <button @click="printReport">导出 PDF</button>
        <button class="primary" :disabled="starting" @click="practice">{{ starting ? '正在组卷…' : '开始针对练习' }}</button>
      </div>
    </div>
    <div v-if="error" class="alert error" role="alert">{{ error }} <button @click="load">重新加载</button></div>
    <div v-if="loading" role="status">正在读取学情报告…</div>
    <template v-else-if="items.length">
      <div class="metrics">
        <div class="card metric"><span>本次得分</span><strong>{{ exam.myScore }} <small>/ {{ exam.totalScore }}</small></strong><small>满分 {{ exam.totalScore }} 分</small></div>
        <div class="card metric">
          <span>班级排名</span><strong>{{ report.classRank ? '第 ' + report.classRank + ' 名' : '—' }}</strong>
          <small>{{ rankNote }}</small>
        </div>
        <div class="card metric"><span>知识点掌握率</span><strong>{{ average }}%</strong><small>本场 {{ items.length }} 个知识点平均值</small></div>
        <div class="card metric"><span>待巩固错题</span><strong>{{ wrong.pendingCount }} 道</strong><small>涉及 {{ pendingKps }} 个知识点</small></div>
      </div>
      <div class="overview">
        <section class="card">
          <h3 class="card-title">知识点掌握度分析</h3>
          <div class="muted">覆盖 {{ items.length }} 个知识点</div>
          <div v-for="item in items" :key="item.kpId" class="point">
            {{ item.kpName }}
            <div class="gauge">
              <div class="bar" :class="item.level"><i :style="{ width: item.mastery + '%' }"></i></div>
              <b>{{ item.mastery }}%</b>
            </div>
          </div>
        </section>
        <section class="card advice">
          <h3 class="card-title">诊断归因与建议</h3>
          <ol>
            <li v-for="item in focus" :key="item.kpId">{{ item.kpName }} · {{ suggestion(item) }}</li>
            <li>建议练习　围绕“{{ target.kpName }}”完成 5 道巩固题，重点复查解题过程。</li>
          </ol>
          <p v-if="report.lowConfidence" class="small muted">部分知识点样本不足，诊断仅供参考。</p>
          <router-link :to="'/student/wrong-items?examId=' + examId">查看关联错题 →</router-link>
        </section>
      </div>
      <details class="card breakdown">
        <summary>诊断明细与计算说明</summary>
        <div class="scroll-table mt16">
          <table class="compact">
            <thead><tr><th>知识点</th><th>分级</th><th>置信度</th><th>有效作答</th><th>平均用时</th><th>难度覆盖</th></tr></thead>
            <tbody>
              <tr v-for="it in items" :key="it.kpId">
                <td data-label="知识点">{{ it.kpName }}</td><td data-label="分级">{{ it.levelLabel }}</td><td data-label="置信度">{{ it.confidenceLabel }}</td>
                <td data-label="有效作答">{{ it.questionCount }} 题</td><td data-label="平均用时">{{ it.avgDurationSec }} 秒</td><td data-label="难度覆盖">{{ it.difficultyCoverage }} 档</td>
              </tr>
            </tbody>
          </table>
        </div>
        <p class="muted">掌握度按题目难度加权计算得分率。80% 及以上为已掌握，60% 至不足 80% 为基本掌握，40% 至不足 60% 为薄弱，低于 40% 为未掌握。作答不足三题或难度单一时，结论仅供参考。排名只计入本班本场有成绩的学生，同分并列。</p>
      </details>
    </template>
    <div v-else-if="!error" class="card"><EmptyState icon="report" text="暂无诊断数据" hint="成绩发布后系统会自动生成学情报告" /></div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import api from '@/api'
import { auth } from '@/stores/auth'
import EmptyState from '@/components/EmptyState.vue'

const router = useRouter()
const exams = ref([])
const examId = ref(Number(useRoute().query.examId))
const exam = computed(() => exams.value.find(e => e.id === examId.value))
const report = ref(null)
const wrong = ref(null)
const loading = ref(true)
const starting = ref(false)
const error = ref('')
const items = computed(() => [...(report.value?.items || [])].sort((a,b) => b.mastery - a.mastery))
const rankNote = computed(() => {
  const { classSize, classRank } = report.value
  if (!classSize) return '暂无排名数据'
  const position = classSize > 1 ? ' · 前 ' + Math.ceil(classRank / classSize * 100) + '%' : ''
  return '班级参评 ' + classSize + ' 人' + position
})
const average = computed(() => (items.value.reduce((sum,it) => sum + it.mastery, 0) / items.value.length).toFixed(1))
const pendingKps = computed(() => new Set(wrong.value.items.filter(w => !w.masteredFlag).map(w => w.kpId)).size)
const focus = computed(() => report.value.weakItems.length ? report.value.weakItems.slice(0,2) : items.value.slice(-2).reverse())
const target = computed(() => focus.value[0])
const date = value => new Date(value).toLocaleDateString('zh-CN', { dateStyle: 'long' })
const printReport = () => window.print()

function suggestion(item) {
  const entry = Object.entries(item.errorTypeDist || {}).filter(([key]) => key !== 'NONE').sort((a,b) => b[1] - a[1])[0]
  if (!entry) return '本次掌握度为 ' + item.mastery + '%，可通过变式题检验迁移能力。'
  const hints = {
    UNANSWERED: '题未作答，建议练习限时解题。',
    PARTIAL: '题只获得部分分数，逐步核对评分要点。',
    BLANK_MISMATCH: '题填空答案不符，注意核对结果和填写顺序。',
    WRONG: '题作答错误，先对照解析查找出错步骤。'
  }
  return entry[1] + ' ' + (hints[entry[0]] || hints.WRONG)
}

async function practice() {
  starting.value = true
  error.value = ''
  try {
    const result = await api.post('/practice/retry', { kpId: target.value.kpId, count: 5 })
    await router.push({ path: '/student/practice', query: { id: result.practice.id } })
  } catch (e) { error.value = e.message }
  finally { starting.value = false }
}

async function load() {
  loading.value = true
  error.value = ''
  report.value = null
  try {
    if (!exams.value.length) {
      exams.value = (await api.get('/exams')).filter(e => e.scorePublished && e.myScore != null)
        .sort((a,b) => Date.parse(b.startAt) - Date.parse(a.startAt))
      if (!exam.value) examId.value = exams.value[0]?.id
    }
    if (!exam.value) return
    const params = { examId: examId.value }
    const [result, mistakes] = await Promise.all([api.get('/diagnosis/student/' + auth.user.id, params), api.get('/wrong-items', params)])
    report.value = result
    wrong.value = mistakes
  } catch (e) { error.value = e.message }
  finally { loading.value = false }
}
onMounted(load)
</script>

<style scoped>
.title { min-width: 0; max-width: 100%; }
select { padding: 0; border: 0; color: var(--text-secondary); background: transparent; cursor: pointer; width: auto; max-width: min(100%,480px); }
.card-title { margin-bottom: 0; }
.point { margin-top: 17px; }
.gauge { display: flex; align-items: center; gap: 12px; }
.gauge b { min-width: 36px; text-align: right; }
.bar { flex: 1; height: 11px; border-radius: 8px; }
.bar i { border-radius: inherit; background: #d6a057; }
.MASTERED i { background: var(--primary); }
.BASIC i { background: #839e89; }
.advice { display: flex; flex-direction: column; }
ol { padding-left: 22px; }
li { margin: 0 0 12px; line-height: 1.75; }
.advice a { margin-top: auto; padding-top: 15px; border-top: 1px solid var(--border); font-weight: 600; }
.breakdown { margin-top: 24px; }
summary { cursor: pointer; font-weight: 600; }
.print-info { display: none; }
@media print {
  .print-info { display: block; }
  .title select { display: none; }
  .actions, .advice a, .breakdown:not([open]) { display: none; }
  .report { print-color-adjust: exact; }
  .metrics { grid-template-columns: repeat(4,minmax(0,1fr)); }
  .card { box-shadow: none; }
  .point, .advice { break-inside: avoid; }
}
</style>
