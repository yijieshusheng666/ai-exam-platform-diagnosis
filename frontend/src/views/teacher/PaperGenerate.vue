<template>
  <div>
    <div class="page-head">
      <div><h2 class="page-title">自动组卷</h2><div class="muted">已配置 {{ form.typeConfigs.reduce((n,t) => n + Number(t.count),0) }} 题 · 当前分值 {{ sumScore }} / {{ form.totalScore }} 分</div></div>
      <div class="row">
        <button @click="showPapers">已有试卷（{{ papers.length }}）</button>
        <button class="primary" :disabled="solving" @click="solve">{{ solving ? '组卷中…' : currentPaperId ? '重新组卷' : '生成试卷' }}</button>
      </div>
    </div>
    <div v-if="error" class="alert error">{{ error }}</div>
    <div v-if="msg" class="alert success">{{ msg }}</div>

    <div class="card">
      <div class="card-title">试卷设置</div>
      <div class="grid-2">
        <div class="field"><label>试卷标题</label><input v-model="form.title" /></div>
        <div class="field">
          <label>学科</label>
          <select v-model="form.subjectId">
            <option v-for="s in subjects" :key="s.id" :value="s.id">{{ s.name }}</option>
          </select>
        </div>
      </div>

      <div class="field">
        <label>总分</label>
        <input v-model.number="form.totalScore" type="number" style="max-width:140px" />
      </div>

      <div class="field">
        <label>题型配比（题量 × 每题分值）</label>
        <table class="ratios">
          <thead><tr><th>题型</th><th>题量</th><th>每题分值</th><th>小计</th><th></th></tr></thead>
          <tbody>
            <tr v-for="(t, i) in form.typeConfigs" :key="i">
              <td>
                <select v-model="t.type">
                  <option v-for="(v, k) in QUESTION_TYPE_LABEL" :key="k" :value="k">{{ v }}</option>
                </select>
              </td>
              <td><input v-model.number="t.count" type="number" min="1" /></td>
              <td><input v-model.number="t.score" type="number" min="1" /></td>
              <td class="nowrap">{{ t.count * t.score }} 分</td>
              <td><button class="small" @click="form.typeConfigs.splice(i, 1)">删除</button></td>
            </tr>
          </tbody>
        </table>
        <button class="small mt8" :disabled="form.typeConfigs.length >= Object.keys(QUESTION_TYPE_LABEL).length" @click="addType">添加题型</button>
        <div class="muted small mt8">
          题型分值合计：<strong :class="{ 'danger-text': sumScore !== form.totalScore }">{{ sumScore }}</strong>
          / 总分 {{ form.totalScore }}
        </div>
      </div>

      <div class="field">
        <label>知识点配比（该知识点及其后代分值占比下限）</label>
        <div v-for="(k, i) in form.kpConfigs" :key="i" class="row mb8">
          <select v-model="k.kpId" class="grow">
            <option v-for="kp in kps" :key="kp.id" :value="kp.id">{{ kp.name }}</option>
          </select>
          <input v-model.number="k.minRatio" type="number" step="0.05" min="0" max="1" style="width:120px" />
          <span class="muted">（0.4 = 不低于 40%）</span>
          <button class="small" @click="form.kpConfigs.splice(i, 1)">删除</button>
        </div>
        <button class="small" @click="form.kpConfigs.push({ kpId: kps[0]?.id, minRatio: 0.4 })">添加知识点约束</button>
      </div>

      <div class="field">
        <label>难度分布（合计须为 1）</label>
        <div class="row">
          <div v-for="d in 5" :key="d" class="row gap8" style="width:auto">
            <span class="small">{{ DIFFICULTY_LABEL[d] }}</span>
            <input v-model.number="form.difficultyDist[d]" type="number" step="0.05" min="0" max="1" style="width:80px" />
          </div>
        </div>
        <div class="muted small mt8">当前合计：{{ sumDiff.toFixed(2) }}</div>
      </div>

      <div class="field">
        <label class="row gap8" style="width:auto">
          <input type="checkbox" v-model="form.excludeRecentExams" style="width:auto" />
          排除近三次考试已用过的题目
        </label>
      </div>

      <div class="row">
        <button class="primary" :disabled="solving" @click="solve">
          {{ solving ? '求解中…' : (currentPaperId ? '锁定题不变，其余重新求解' : '按约束自动组卷') }}
        </button>
        <button v-if="currentPaperId" @click="reset">新建试卷</button>
      </div>
    </div>

    <div v-if="result && !result.feasible" class="card">
      <div class="card-title">组卷缺口（不成卷）</div>
      <div class="alert warn">
        约束无法满足，系统不强行成卷、不产生半成品试卷。请根据下列缺口调整约束后再次求解。
      </div>
      <div v-for="(g, i) in result.gaps" :key="i" class="card">
        <div><strong>缺口位置：</strong>{{ g.message }}</div>
        <div class="muted small">要求 {{ g.required }} / 可用 {{ g.available }} / 缺 {{ g.shortage }}</div>
        <div class="mt8"><strong>处置建议：</strong></div>
        <ul class="small">
          <li>{{ g.suggestRelaxDifficulty }}</li>
          <li>{{ g.suggestReplaceKp }}</li>
          <li>{{ g.suggestReduceTypeWeight }}</li>
        </ul>
      </div>
    </div>

    <div v-if="paper" id="paper-detail" class="card" style="scroll-margin-top:96px">
      <div class="card-title">
        试卷 #{{ paper.id }} · {{ paper.title }}
        <span class="tag success">总分 {{ paper.totalScore }}</span>
        <span class="tag" :class="paper.integrity.passed ? 'success' : 'danger'">
          完整性检查{{ paper.integrity.passed ? '通过' : '未通过' }}
        </span>
        <span v-if="result.elapsedMs != null" class="muted small">求解耗时 {{ result.elapsedMs }} ms</span>
      </div>
      <div v-if="result.notes && result.notes.length" class="alert info">
        <div v-for="(n, i) in result.notes" :key="i">{{ n }}</div>
      </div>
      <div v-if="!paper.integrity.passed" class="alert error">
        <div v-for="(p, i) in paper.integrity.problems" :key="i">{{ p }}</div>
      </div>

      <table class="compact">
        <thead>
          <tr><th>题序</th><th>题型</th><th>题干</th><th>分值</th><th>难度</th><th>主知识点</th><th>锁定</th></tr>
        </thead>
        <tbody>
          <tr v-for="q in paper.questions" :key="q.questionId">
            <td data-label="题序">{{ q.seq }}</td>
            <td data-label="题型"><span class="tag">{{ q.typeLabel }}</span></td>
            <td data-label="题干" style="max-width:360px"><div class="stem small">{{ q.stem }}</div></td>
            <td data-label="分值"><input v-model.number="q.score" type="number" min="1" style="width:70px" @change="recalc" /></td>
            <td data-label="难度"><span class="tag">{{ q.difficultyLabel }}</span></td>
            <td data-label="主知识点" class="small">{{ q.primaryKpName }}</td>
            <td data-label="锁定">
              <input type="checkbox" style="width:auto" :checked="q.locked" @change="q.locked = $event.target.checked" />
            </td>
          </tr>
        </tbody>
      </table>
      <div class="row mt16">
        <span class="muted">调整后总分：<strong>{{ adjustedScore }}</strong></span>
        <button class="primary" @click="saveAdjust">保存微调（替换/增删/调序/调分值/锁定）</button>
      </div>
    </div>

    <div class="card">
      <div class="card-title" id="papers" style="scroll-margin-top:100px">已有试卷</div>
      <EmptyState v-if="!papers.length" icon="paper" text="暂无试卷" hint="设置题型与难度后即可生成试卷" />
      <table class="compact">
        <thead><tr><th>ID</th><th>标题</th><th>总分</th><th>创建时间</th><th class="right">操作</th></tr></thead>
        <tbody>
          <tr v-for="p in papers" :key="p.id">
            <td data-label="ID">{{ p.id }}</td><td data-label="标题">{{ p.title }}</td><td data-label="总分">{{ p.totalScore }}</td>
            <td data-label="创建时间" class="small">{{ p.createdAt }}</td>
            <td data-label="操作" class="right"><button class="small" @click="openPaper(p)">查看并微调</button></td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>

<script setup>
import { useRoute } from 'vue-router'
import { ref, reactive, computed, onMounted, nextTick } from 'vue'
import api from '@/api'
import { QUESTION_TYPE_LABEL, DIFFICULTY_LABEL } from '@/stores/auth'
import Icon from '@/components/Icon.vue'
import EmptyState from '@/components/EmptyState.vue'

const subjects = ref([])
const kps = ref([])
const query = useRoute().query
const papers = ref([])
const result = ref(null)
const paper = ref(null)
const currentPaperId = ref(null)
const solving = ref(false)
const error = ref('')
const msg = ref('')

const form = reactive({
  title: '自动组卷试卷',
  subjectId: null,
  totalScore: 100,
  typeConfigs: [
    { type: 'SINGLE', count: 10, score: 3 },
    { type: 'MULTI', count: 5, score: 4 },
    { type: 'JUDGE', count: 5, score: 2 },
    { type: 'BLANK', count: 5, score: 4 },
    { type: 'SHORT', count: 2, score: 10 }
  ],
  kpConfigs: [],
  difficultyDist: { 1: 0.2, 3: 0.6, 4: 0.2 },
  excludeRecentExams: true
})

const sumScore = computed(() => form.typeConfigs.reduce((a, t) => a + t.count * t.score, 0))
const sumDiff = computed(() => Object.values(form.difficultyDist).reduce((a, v) => a + (Number(v) || 0), 0))
const adjustedScore = computed(() => paper.value
  ? paper.value.questions.reduce((a, q) => a + (Number(q.score) || 0), 0) : 0)

function showPapers() {
  document.getElementById('papers')?.scrollIntoView()
}
function addType() {
  const type = Object.keys(QUESTION_TYPE_LABEL).find(k => !form.typeConfigs.some(t => t.type === k))
  if (type) form.typeConfigs.push({ type, count: 1, score: 2 })
}
function recalc() { /* 由 adjustedScore 响应式计算 */ }

async function solve() {
  error.value = ''; msg.value = ''
  solving.value = true
  try {
    if (!form.title.trim() || !form.subjectId) throw new Error('请填写标题并选择学科')
    if (sumScore.value !== form.totalScore) throw new Error('题型分值合计必须等于试卷总分')
    if (Math.abs(sumDiff.value - 1) > 0.0001) throw new Error('难度占比之和必须为 1')
    if (new Set(form.typeConfigs.map(t => t.type)).size !== form.typeConfigs.length) throw new Error('题型不能重复')
    const body = {
      title: form.title,
      subjectId: form.subjectId,
      paperId: currentPaperId.value || null,
      constraints: {
        totalScore: form.totalScore,
        typeConfigs: form.typeConfigs,
        kpConfigs: form.kpConfigs,
        difficultyDist: form.difficultyDist,
        excludeRecentExams: form.excludeRecentExams,
        excludeQuestionIds: [],
        timeoutMs: 4500
      }
    }
    const r = await api.post('/papers/generate', body)
    result.value = r.solveResult
    paper.value = r.paper || null
    if (r.paper) {
      currentPaperId.value = r.paper.id
      msg.value = `成卷成功，耗时 ${r.solveResult.elapsedMs} ms`
    }
    await loadPapers()
    await nextTick()
    document.getElementById('paper-detail')?.scrollIntoView()
  } catch (e) { error.value = e.message } finally { solving.value = false }
}

async function saveAdjust() {
  error.value = ''
  try {
    const body = {
      questions: paper.value.questions.map((q) => ({
        questionId: q.questionId, seq: q.seq, score: Number(q.score), locked: !!q.locked
      }))
    }
    paper.value = await api.put(`/papers/${paper.value.id}/questions`, body)
    msg.value = '微调已保存'
    await loadPapers()
  } catch (e) { error.value = e.message }
}

async function openPaper(p) {
  try {
    paper.value = await api.get(`/papers/${p.id}`)
    currentPaperId.value = p.id
    const constraints = paper.value.constraints || {}
    Object.assign(form, constraints, {
      kpConfigs: constraints.kpConfigs || [],
      difficultyDist: constraints.difficultyDist || {},
      title: paper.value.title,
      subjectId: paper.value.subjectId
    })
    result.value = { feasible: true, notes: [] }
    await nextTick()
    document.getElementById('paper-detail')?.scrollIntoView()
  } catch (e) { error.value = e.message }
}

function reset() {
  currentPaperId.value = null
  paper.value = null
  result.value = null
}

async function loadPapers() {
  try { papers.value = await api.get('/papers') } catch (e) { /* 忽略 */ }
}

onMounted(async () => {
  try {
    subjects.value = await api.get('/organizations/subjects')
    form.subjectId = subjects.value[0]?.id
    kps.value = (await api.get('/knowledge-points')).filter((k) => k.level >= 2)
  } catch (e) { error.value = e.message }
  await loadPapers()
  const selected = papers.value.find(p => p.id === Number(query.paperId))
  if (selected) await openPaper(selected)
})
</script>

<style scoped>
.danger-text { color: var(--danger); }
ul { margin: 4px 0 0; padding-left: 20px; }
@media(max-width:700px) {
  .ratios { table-layout: fixed; min-width: 0; }
  .ratios td, .ratios th { padding: 9px 2px; min-width: 0; font-size: 12px; }
  .ratios th:first-child { width: 27%; }
  .ratios select, .ratios input, .ratios button { padding-inline: 4px; font-size: 13px; }
}
</style>
