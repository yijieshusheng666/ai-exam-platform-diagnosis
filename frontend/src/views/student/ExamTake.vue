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

    <div v-else-if="!ready" class="card">
      <button v-if="error" @click="load">重试</button><span v-else>正在恢复答题进度…</span>
    </div>
    <div v-else-if="!submitResult">
      <div class="exam-bar">
        <div>
          <strong>{{ paper.title }}</strong>
          <span class="muted small"> · 共 {{ paper.questions.length }} 题 / {{ paper.totalScore }} 分</span>
        </div>
        <div class="row gap8">
          <span v-if="offline" class="tag danger">同步中断</span>
          <span class="small muted" role="status">{{ saveState }}</span>
          <span class="countdown" :class="{ danger: remain < 300 }">{{ fmt(remain) }}</span>
          <button class="primary" v-if="paper.allowEarlySubmit" :disabled="submitting || !remain" @click="confirmSubmit()">
            {{ submitting ? '提交中…' : '交卷' }}
          </button>
          <span v-else class="tag">到时自动交卷</span>
        </div>
      </div>
      <div v-if="storageError" class="alert error">浏览器无法暂存答案，请保持联网，等待同步后再离开。</div>
      <div v-if="warning && remain" role="alert" class="alert warn">{{ warning }}</div>
      <div v-if="!remain" class="alert info">时间已到，作答已锁定。<button @click="confirmSubmit(true)" :disabled="submitting">确认交卷状态</button></div>
      <div class="exam-body" :inert="submitting || !remain ? '' : null">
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
            <button :aria-pressed="isSelected(o.key)" v-for="o in cur.options" :key="o.key" class="option"
              :class="{ selected: isSelected(o.key) }" @click="choose(o.key)">
              <span class="key">{{ o.key }}.</span>
              <span>{{ o.content }}</span>
            </button>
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
        <div v-if="submitResult.submitType === 'AUTO' && pending.size" class="alert warn">仍有未上传的答案，请在考试窗口结束前从考试列表申请补交。</div>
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
import { useRoute } from 'vue-router'
import api from '@/api'
import { auth } from '@/stores/auth'
import { draftKey, readDraft, storeDraft } from '@/examDraft'

const route = useRoute()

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
let localKey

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

let saving = false
let delay
let endTime
let disposed = false
const pending = new Map()
const saveState = ref('正在恢复答案…')
const ready = ref(false)
const warning = ref('')
const storageError = ref(false)

function persist() {
  storageError.value = !storeDraft(localKey, pending)
  saveState.value = pending.size ? '待同步 ' + pending.size + ' 题' : '已同步'
}

function save(questionId) {
  pending.set(questionId, { questionId, content: answers.value[questionId] ?? null, marked: !!marked.value[questionId] })
  persist()
  clearTimeout(delay)
  delay = setTimeout(flushLocal, 180)
}

// Serialize saves. A response must never acknowledge edits made after its request started.
async function flushLocal() {
  if (saving || !ready.value || submitResult.value || disposed || remain.value <= 0) return
  saving = true
  try {
    while (pending.size && !submitting.value && !disposed && remain.value > 0) {
      const [id, item] = pending.entries().next().value
      await api.post('/sessions/' + paper.value.sessionId + '/answers', item)
      if (pending.get(id) === item) pending.delete(id)
      persist()
      offline.value = false
    }
  } catch (e) {
    offline.value = true
    if (e.code === 409) await syncTime()
  } finally {
    saving = false
  }
}

async function confirmSubmit(auto = false) {
  if (!ready.value || submitting.value || submitResult.value) return
  if (!auto && !window.confirm('确认交卷？已答 ' + countAnswered.value + ' / ' + paper.value.questions.length + ' 题，未答题目按零分计。')) return
  submitting.value = true
  error.value = ''
  try {
    const payload = paper.value.questions.map(({ questionId }) => ({
      questionId, content: answers.value[questionId] ?? null, marked: !!marked.value[questionId]
    }))
    const result = await api.post('/sessions/' + paper.value.sessionId + '/submit', { answers: auto ? [] : payload })
    if (result.submitType === 'MANUAL') {
      pending.clear()
      persist()
    }
    submitResult.value = result
    stopTimers()
  } catch (e) {
    error.value = e.message + (auto ? '。系统将按截止前已保存的答案自动交卷，联网后可返回考试列表核对。' : '')
  } finally {
    submitting.value = false
  }
}

function stopTimers() {
  clearInterval(timer)
  clearInterval(hb)
  clearTimeout(delay)
}

function tick() {
  const previous = remain.value
  remain.value = Math.max(0, Math.ceil((endTime - Date.now()) / 1000))
  for (const seconds of [300, 60]) {
    if (previous > seconds && remain.value <= seconds) warning.value = '剩余不足 ' + seconds / 60 + ' 分钟，请检查作答。'
  }
  if (remain.value === 0 && !submitting.value && !submitResult.value) {
    clearInterval(timer)
    confirmSubmit(true)
  }
}

async function syncTime() {
  if (!ready.value || disposed || submitResult.value) return
  try {
    const r = await api.post('/sessions/' + paper.value.sessionId + '/heartbeat')
    if (disposed || submitResult.value) return
    offline.value = false
    endTime = Date.now() + (r.status === 'IN_PROGRESS' ? r.remainingSeconds * 1000 : 0)
    if (r.status !== 'IN_PROGRESS' || r.remainingSeconds <= 0) tick()
    else await flushLocal()
  } catch {
    offline.value = true
  }
}

async function load() {
  error.value = ''
  try {
    const data = await api.get('/exams/' + examId + '/paper')
    if (disposed) return
    paper.value = data
    if (!data.contentAvailable) return
    const st = await api.get('/sessions/' + data.sessionId)
    if (disposed) return
    localKey = draftKey(auth.user.id, data.sessionId)
    const local = readDraft(localKey)
    for (const item of local) pending.set(item.questionId, item)
    for (const item of [...st.answers, ...local]) {
      answers.value[item.questionId] = item.content
      marked.value[item.questionId] = item.marked
    }
    persist()
    ready.value = true
    remain.value = st.remainingSeconds
    endTime = Date.now() + st.remainingSeconds * 1000
    timer = setInterval(tick, 250)
    hb = setInterval(syncTime, 15000)
    flushLocal()
  } catch (e) {
    error.value = e.message
  }
}

let hiddenAt
function onVisibility() {
  if (!ready.value || submitResult.value) return
  if (!document.hidden) {
    tick()
    syncTime()
  }
  if (!paper.value.proctorEnabled) return
  if (document.hidden) hiddenAt = Date.now()
  else if (hiddenAt) {
    api.post('/sessions/' + paper.value.sessionId + '/behaviors', {
      type: 'BLUR', detail: { durationMs: Date.now() - hiddenAt }
    }).catch(() => {})
    hiddenAt = null
  }
}
function blockCopy(e) {
  if (ready.value && !submitResult.value && paper.value.proctorEnabled) e.preventDefault()
}
onMounted(() => {
  load()
  window.addEventListener('online', syncTime)
  document.addEventListener('visibilitychange', onVisibility)
  for (const type of ['copy', 'paste', 'contextmenu']) document.addEventListener(type, blockCopy)
})
onUnmounted(() => {
  disposed = true
  stopTimers()
  window.removeEventListener('online', syncTime)
  document.removeEventListener('visibilitychange', onVisibility)
  for (const type of ['copy', 'paste', 'contextmenu']) document.removeEventListener(type, blockCopy)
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
  .exam-bar { flex-wrap: wrap; padding: 10px; gap: 6px; }
  .exam-body { flex-direction: column; }
  .q-panel { width: 100%; }
  .card-panel { width: 100%; position: static; }
}
</style>
