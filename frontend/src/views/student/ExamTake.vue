<template>
  <div>
    <div v-if="error" class="alert error">{{ error }}</div>

    <div v-if="paper && !paper.contentAvailable" class="card">
      <div class="alert info">{{ paper.unavailableReason }}</div>
      <div class="row">
        <span><strong>{{ paper.title }}</strong></span>
        <span class="muted">窗口 {{ paper.startAt }} ~ {{ paper.endAt }}</span>
        <span class="muted">时长 {{ paper.duration }} 分钟</span>
      </div>
      <button class="mt16" @click="$router.push('/student/exams')">返回</button>
    </div>

    <div v-else-if="paper">
      <div class="exam-bar">
        <div>
          <strong>{{ paper.title }}</strong>
          <span class="muted small"> · 共 {{ paper.questions.length }} 题 / {{ paper.totalScore }} 分</span>
        </div>
        <div class="row gap8">
          <span v-if="offline" class="tag danger">网络中断，答案本地暂存</span>
          <span class="countdown" :class="{ danger: remain < 300 }">{{ fmt(remain) }}</span>
          <button class="primary" :disabled="submitting" @click="confirmSubmit">
            {{ submitting ? '提交中…' : '交卷' }}
          </button>
        </div>
      </div>

      <div class="exam-body">
        <div class="q-panel card">
          <div v-if="cur" class="q-head">
            <span class="tag primary">第 {{ curIndex + 1 }} 题</span>
            <span class="tag">{{ cur.typeLabel }}</span>
            <span class="tag">{{ cur.score }} 分</span>
            <button class="small" :class="{ primary: marked[cur.questionId] }" @click="toggleMark">
              {{ marked[cur.questionId] ? '已标记' : '标记本题' }}
            </button>
          </div>

          <div v-if="cur" class="stem mb16">{{ cur.stem }}</div>

          <div v-if="cur && hasOptions(cur)">
            <div v-for="o in cur.options" :key="o.key" class="option"
              :class="{ selected: isSelected(o.key) }" @click="choose(o.key)">
              <span class="key">{{ o.key }}.</span>
              <span>{{ o.content }}</span>
            </div>
          </div>

          <div v-else-if="cur && cur.type === 'BLANK'">
            <div v-for="(_, i) in blankSlots" :key="i" class="field">
              <label>第 {{ i + 1 }} 空</label>
              <input :value="(answers[cur.questionId] || [])[i] || ''"
                @input="setBlank(i, $event.target.value)" />
            </div>
          </div>

          <div v-else-if="cur">
            <textarea :value="answers[cur.questionId] || ''"
              placeholder="请作答…" @input="setText($event.target.value)"></textarea>
          </div>

          <div class="row mt16">
            <button :disabled="curIndex === 0" @click="curIndex--">上一题</button>
            <button :disabled="curIndex === paper.questions.length - 1" @click="curIndex++">下一题</button>
          </div>
        </div>

        <div class="card-panel card">
          <div class="card-title">答题卡</div>
          <div class="qcard">
            <button v-for="(q, i) in paper.questions" :key="q.questionId" class="qnum"
              :class="[stateOf(q.questionId), { current: i === curIndex }]" @click="curIndex = i">{{ i + 1 }}</button>
          </div>
          <div class="legend mt16">
            <span><i class="dot answered"></i>已答 {{ countAnswered }}</span>
            <span><i class="dot marked"></i>标记 {{ countMarked }}</span>
            <span><i class="dot"></i>未答 {{ paper.questions.length - countAnswered }}</span>
          </div>
        </div>
      </div>
    </div>

    <div v-if="submitResult" class="modal-backdrop">
      <div class="modal">
        <div class="modal-title">交卷结果</div>
        <div class="alert success">
          交卷成功（{{ submitResult.submitType === 'AUTO' ? '到时自动交卷' : '主动交卷' }}）
        </div>
        <div class="muted small">提交时间：{{ submitResult.submittedAt }}</div>
        <div v-if="submitResult.diffCount" class="alert warn mt8">
          客户端与服务端记录存在 {{ submitResult.diffCount }} 处差异，已以客户端为准并记录。
        </div>
        <div class="modal-footer">
          <button class="primary" @click="$router.push('/student/exams')">返回考试列表</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import api from '@/api'

const route = useRoute()
const router = useRouter()
const examId = route.params.id

const paper = ref(null)
const curIndex = ref(0)
const answers = ref({})
const marked = ref({})
const remain = ref(0)
const error = ref('')
const offline = ref(false)
const submitting = ref(false)
const submitResult = ref(null)

let timer = null
let hb = null
let localKey = `ai_exam_answers_${examId}`

const cur = computed(() => (paper.value ? paper.value.questions[curIndex.value] : null))
const countAnswered = computed(() => paper.value
  ? paper.value.questions.filter((q) => hasAnswer(q.questionId)).length : 0)
const countMarked = computed(() => Object.values(marked.value).filter(Boolean).length)
const blankSlots = computed(() => {
  if (!cur.value || cur.value.type !== 'BLANK') return []
  const n = (cur.value.stem.match(/_{3,}/g) || []).length
  return Array.from({ length: Math.max(1, n) })
})

function hasOptions(q) { return q.options && q.options.length > 0 }
function hasAnswer(qid) {
  const v = answers.value[qid]
  if (v === undefined || v === null) return false
  if (Array.isArray(v)) return v.some((x) => x !== '' && x !== null && x !== undefined)
  return String(v).trim() !== ''
}
function stateOf(qid) {
  if (marked.value[qid]) return 'marked'
  return hasAnswer(qid) ? 'answered' : ''
}
function isSelected(key) {
  const v = answers.value[cur.value.questionId]
  return Array.isArray(v) ? v.includes(key) : v === key
}
function fmt(s) {
  const m = Math.floor(s / 60)
  const x = s % 60
  return `${String(m).padStart(2, '0')}:${String(x).padStart(2, '0')}`
}

/** 作答变更后自动保存，保存粒度为单题，只提交增量。 */
async function save(questionId) {
  persistLocal()
  try {
    await api.post(`/sessions/${paper.value.sessionId}/answers`, {
      questionId,
      content: answers.value[questionId] ?? null,
      marked: !!marked.value[questionId],
      durationSec: 0
    })
    offline.value = false
  } catch (e) {
    // 网络中断时本地暂存，恢复后补传
    offline.value = true
  }
}

function persistLocal() {
  try {
    localStorage.setItem(localKey, JSON.stringify({ answers: answers.value, marked: marked.value }))
  } catch (e) { /* 忽略存储异常 */ }
}

function choose(key) {
  const qid = cur.value.questionId
  if (cur.value.type === 'MULTI') {
    const cur0 = Array.isArray(answers.value[qid]) ? [...answers.value[qid]] : []
    const i = cur0.indexOf(key)
    if (i >= 0) cur0.splice(i, 1)
    else cur0.push(key)
    cur0.sort()
    answers.value[qid] = cur0
  } else {
    answers.value[qid] = key
  }
  save(qid)
}
function setBlank(i, v) {
  const qid = cur.value.questionId
  const arr = Array.isArray(answers.value[qid]) ? [...answers.value[qid]] : []
  arr[i] = v
  answers.value[qid] = arr
  save(qid)
}
function setText(v) {
  const qid = cur.value.questionId
  answers.value[qid] = v
  save(qid)
}
function toggleMark() {
  const qid = cur.value.questionId
  marked.value[qid] = !marked.value[qid]
  save(qid)
}

/** 网络恢复后先提交本地增量。 */
async function flushLocal() {
  if (!paper.value) return
  for (const q of paper.value.questions) {
    if (hasAnswer(q.questionId) || marked.value[q.questionId]) {
      await save(q.questionId)
    }
  }
}

async function confirmSubmit() {
  if (!window.confirm(`确认交卷？已答 ${countAnswered.value} / ${paper.value.questions.length} 题，未答题目按零分计。`)) return
  submitting.value = true
  try {
    const payload = paper.value.questions.map((q) => ({
      questionId: q.questionId,
      content: answers.value[q.questionId] ?? null,
      marked: !!marked.value[q.questionId],
      durationSec: 0
    }))
    submitResult.value = await api.post(`/sessions/${paper.value.sessionId}/submit`, { answers: payload })
    localStorage.removeItem(localKey)
    stopTimers()
  } catch (e) {
    error.value = e.message
  } finally {
    submitting.value = false
  }
}

function stopTimers() {
  if (timer) clearInterval(timer)
  if (hb) clearInterval(hb)
  timer = null
  hb = null
}

/** 倒计时结束前五分钟与一分钟各提示一次。 */
function tick() {
  if (remain.value > 0) remain.value--
  if (remain.value === 300) window.alert('距离交卷还有 5 分钟')
  if (remain.value === 60) window.alert('距离交卷还有 1 分钟')
  if (remain.value <= 0) {
    stopTimers()
    confirmSubmit()
  }
}

async function load() {
  try {
    paper.value = await api.get(`/exams/${examId}/paper`)
    if (!paper.value.contentAvailable) return
    remain.value = paper.value.remainingSeconds || 0

    // 断线续答：优先使用服务端记录，缺失时回填本地暂存
    const st = await api.get(`/sessions/${paper.value.sessionId}`)
    for (const a of st.answers || []) {
      answers.value[a.questionId] = a.content
      if (a.marked) marked.value[a.questionId] = true
    }
    try {
      const local = JSON.parse(localStorage.getItem(localKey) || 'null')
      if (local) {
        for (const [k, v] of Object.entries(local.answers || {})) {
          if (!hasAnswer(k)) answers.value[k] = v
        }
        for (const [k, v] of Object.entries(local.marked || {})) {
          if (v) marked.value[k] = true
        }
      }
    } catch (e) { /* 忽略 */ }

    timer = setInterval(tick, 1000)
    hb = setInterval(async () => {
      try {
        const r = await api.post(`/sessions/${paper.value.sessionId}/heartbeat`)
        remain.value = r.remainingSeconds
        if (offline.value) await flushLocal()
      } catch (e) {
        offline.value = true
      }
    }, 15000)
  } catch (e) {
    error.value = e.message
  }
}

/** 防作弊：切屏检测与复制禁用，仅形成异常行为记录，不直接判为作弊。 */
function onBlur() {
  if (!paper.value || !paper.value.sessionId || !paper.value.proctorEnabled) return
  api.post(`/sessions/${paper.value.sessionId}/behaviors`, {
    type: 'BLUR', detail: { occurredAt: new Date().toISOString() }
  }).catch(() => {})
}
function onVisibility() {
  if (document.hidden) onBlur()
}
function blockCopy(e) {
  if (paper.value && paper.value.contentAvailable) e.preventDefault()
}

onMounted(() => {
  load()
  window.addEventListener('blur', onBlur)
  document.addEventListener('visibilitychange', onVisibility)
  document.addEventListener('copy', blockCopy)
  document.addEventListener('contextmenu', blockCopy)
})

onUnmounted(() => {
  stopTimers()
  window.removeEventListener('blur', onBlur)
  document.removeEventListener('visibilitychange', onVisibility)
  document.removeEventListener('copy', blockCopy)
  document.removeEventListener('contextmenu', blockCopy)
})
</script>

<style scoped>
.exam-bar {
  background: #fff; border: 1px solid var(--border); border-radius: var(--radius);
  padding: 12px 18px; margin-bottom: 16px;
  display: flex; justify-content: space-between; align-items: center; gap: 12px;
  position: sticky; top: 52px; z-index: 20;
  box-shadow: var(--shadow-sm);
}
.countdown {
  font-size: 20px; font-weight: 600; font-variant-numeric: tabular-nums;
  color: var(--text); padding: 2px 10px; border-radius: var(--radius-sm);
  background: var(--panel-soft); border: 1px solid var(--border);
}
.countdown.danger { color: var(--danger); background: var(--danger-soft); border-color: var(--danger-border); }

.exam-body { display: flex; gap: 16px; align-items: flex-start; }
.q-panel { flex: 1; min-width: 0; margin-bottom: 0; }
.card-panel { width: 232px; flex-shrink: 0; position: sticky; top: 120px; margin-bottom: 0; }
.q-head { display: flex; gap: 8px; align-items: center; margin-bottom: 14px; flex-wrap: wrap; }

.qcard { display: grid; grid-template-columns: repeat(5, 1fr); gap: 6px; }
.qnum {
  padding: 0; height: 32px; font-size: 13px; border-radius: var(--radius-sm);
  border: 1px solid var(--border); background: #fff; color: var(--text-secondary);
}
.qnum:hover { border-color: var(--border-strong); background: var(--panel-soft); }
.qnum.answered { background: var(--primary-soft); border-color: var(--primary-soft-border); color: var(--primary-hover); font-weight: 600; }
.qnum.marked { background: var(--warn-soft); border-color: var(--warn-border); color: var(--warn); font-weight: 600; }
.qnum.current { box-shadow: 0 0 0 2px rgba(77, 142, 232, .35); }

.legend { display: flex; flex-direction: column; gap: 5px; font-size: 12px; color: var(--muted); }
.dot { display: inline-block; width: 10px; height: 10px; border-radius: 3px; border: 1px solid var(--border-strong); margin-right: 6px; vertical-align: -1px; }
.dot.answered { background: var(--primary-soft); border-color: var(--primary-soft-border); }
.dot.marked { background: var(--warn-soft); border-color: var(--warn-border); }

@media (max-width: 960px) {
  .exam-body { flex-direction: column; }
  .card-panel { width: 100%; position: static; }
}
</style>
