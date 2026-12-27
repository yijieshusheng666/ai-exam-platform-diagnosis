<template>
  <div class="room">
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
      <header class="exam-bar">
        <div class="paper-name"><Brand /><span :title="paper.title">{{ paper.title }}</span></div>
        <div class="sync" role="status">
          <span v-if="offline" class="tag danger">同步中断</span>
          <template v-else><i :class="{ ok: saveState === '已同步' }"></i>{{ savedAt && saveState === '已同步' ? '已自动保存 · ' + savedAt : saveState }}</template>
        </div>
        <div class="tools">
          <span class="countdown" :class="{ danger: remain < 300 }"><Icon name="clock" :size="18" /> 剩余 <b>{{ fmt(remain) }}</b></span>
          <button class="primary" v-if="paper.allowEarlySubmit" :disabled="submitting || !remain" @click="confirmSubmit()">
            {{ submitting ? '提交中…' : '交卷' }}
          </button>
          <span v-else class="tag">到时自动交卷</span>
        </div>
      </header>
      <div v-if="storageError" class="alert error">浏览器无法暂存答案，请保持联网，等待同步后再离开。</div>
      <div v-if="warning && remain" role="alert" class="alert warn">{{ warning }}</div>
      <div v-if="!remain" class="alert info">时间已到，作答已锁定。<button @click="confirmSubmit(true)" :disabled="submitting">确认交卷状态</button></div>
      <div class="exam-body" :inert="submitting || !remain ? '' : null">
        <div class="q-panel card">
          <div v-if="cur" class="q-head">
            <strong>第 {{ curIndex + 1 }} 题 · {{ cur.typeLabel }}</strong>
            <span class="tag primary">{{ cur.score }} 分</span>
            <button :aria-pressed="!!marked[cur.questionId]" :class="{ primary: marked[cur.questionId] }" @click="toggleMark">
              <Icon name="flag" :size="18" /> {{ marked[cur.questionId] ? '取消标记' : '标记待查' }}
            </button>
          </div>
          <div class="question">
            <div v-if="cur" class="stem">{{ cur.stem }}</div>
            <div v-if="cur && hasOptions(cur)">
              <button :aria-pressed="isSelected(o.key)" v-for="o in cur.options" :key="o.key" class="option"
                :class="{ selected: isSelected(o.key) }" @click="choose(o.key)">
                <i :class="{ square: cur.type === 'MULTI' }"></i>
                <span>{{ o.key }}. {{ o.content }}</span>
              </button>
            </div>

            <div v-else-if="cur && cur.type === 'BLANK'">
              <div v-for="(_, i) in blankSlots" :key="i" class="field">
                <label>第 {{ i + 1 }} 空</label>
                <input :aria-label="'第' + (i+1) + '空'" :value="(answers[cur.questionId] || [])[i] || ''"
                  @input="setBlank(i, $event.target.value)" />
              </div>
            </div>

            <div v-else-if="cur">
              <textarea rows="6" aria-label="答案" :value="answers[cur.questionId] || ''"
                placeholder="请作答…" @input="setText($event.target.value)"></textarea>
            </div>
          </div>
          <div class="q-foot">
            <button :disabled="curIndex === 0" @click="move(curIndex - 1)">上一题</button>
            <button class="primary" :disabled="curIndex === paper.questions.length - 1" @click="move(curIndex + 1)">下一题</button>
          </div>
        </div>

        <aside class="card-panel card">
          <h2 class="q-head">答题卡</h2>
          <div class="legend">
            <span><i class="dot answered"></i>已答 {{ countAnswered }}</span>
            <span><i class="dot"></i>未答 {{ paper.questions.length - countAnswered }}</span>
            <span><i class="dot marked"></i>标记 {{ countMarked }}</span>
          </div>
          <div class="qcard">
            <button v-for="(q, i) in paper.questions" :key="q.questionId" class="qnum"
              :aria-current="i === curIndex ? 'step' : null"
              :aria-label="'第 ' + (i+1) + ' 题，' + (hasAnswer(q.questionId) ? '已答' : '未答') + (marked[q.questionId] ? '，已标记' : '')"
              :class="{ answered: hasAnswer(q.questionId), marked: marked[q.questionId], current: i === curIndex }"
              @click="move(i)">{{ i + 1 }}</button>
          </div>
          <div class="muted hint">作答后自动保存 · 共 {{ paper.questions.length }} 题 / {{ paper.totalScore }} 分</div>
        </aside>
      </div>
    </div>

    <ModalPanel v-if="submitResult">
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
    </ModalPanel>
  </div>
</template>

<script setup>
import ModalPanel from '@/components/ModalPanel.vue'
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { useRoute } from 'vue-router'
import Brand from '@/components/Brand.vue'
import Icon from '@/components/Icon.vue'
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
function move(index) {
  curIndex.value = index
  window.scrollTo(0,0)
}
function isSelected(key) {
  const v = answers.value[cur.value.questionId]
  return Array.isArray(v) ? v.includes(key) : v === key
}
function fmt(s) {
  return [Math.floor(s / 3600), Math.floor(s / 60) % 60, s % 60].map(n => String(n).padStart(2, '0')).join(':')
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
const savedAt = ref('')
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
      savedAt.value = new Date().toTimeString().slice(0,5)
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
.room > .card, .room > .alert, .exam-bar ~ .alert { margin: 18px auto; width: min(94%, 1400px); }
.exam-bar {
  background: white; border-bottom: 1px solid var(--border); padding: 0 24px;
  display: grid; grid-template-columns: 1fr auto 1fr; align-items: center; gap: 14px;
  position: sticky; top: 0; z-index: 20; min-height: 76px;
}
.paper-name, .tools, .sync, .countdown { display: flex; align-items: center; gap: 8px; }
.paper-name { min-width: 0; gap: 24px; }
.paper-name > span:last-child { border-left: 1px solid var(--border); padding-left: 24px; overflow: hidden; white-space: nowrap; text-overflow: ellipsis; }
.tools { justify-content: flex-end; gap: 16px; }
.sync { color: var(--muted); }
.sync i { width: 9px; height: 9px; border-radius: 50%; background: #e3af53; }
.sync i.ok { background: #81b59a; }
.countdown { padding: 6px 12px; border: 1px solid var(--border); border-radius: 8px; box-shadow: var(--shadow-sm); white-space: nowrap; }
.countdown b { font: 15px Consolas,monospace; }
.countdown.danger { color: var(--danger); background: var(--danger-soft); }
.exam-body { max-width: 1500px; margin: 0 auto; padding: 44px 34px; display: grid; grid-template-columns: minmax(0,1fr) 350px; gap: 26px; align-items: start; }
.exam-body .card { padding: 0; margin: 0; }
.q-head, .q-foot { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; padding: 16px 24px; margin: 0; min-height: 80px; }
.q-head { border-bottom: 1px solid var(--border); font-size: 18px; font-weight: 600; }
.q-head .tag { font-size: 14px; font-weight: 400; }
.q-head button { margin-left: auto; font-size: 14px; font-weight: 400; padding-inline: 12px; }
.q-foot { justify-content: space-between; border-top: 1px solid var(--border); }
.question { padding: 24px; }
.stem { font-size: 19px; line-height: 1.65; margin-bottom: 24px; }
.option { min-height: 64px; margin: 12px 0 0; padding: 12px 17px; font-size: 19px; align-items: center; gap: 14px; border-color: var(--border); }
.option i { flex: none; width: 18px; height: 18px; border-radius: 50%; border: 1px solid #b7bab8; }
.option i.square { border-radius: 4px; }
.option.selected { border-color: var(--primary); color: var(--primary); }
.option.selected i { border: 5px solid #43698f; background: white; }
.card-panel { position: sticky; top: 100px; max-height: calc(100dvh - 124px); overflow: auto; }
.legend { padding: 24px; display: flex; gap: 24px; color: var(--text-secondary); }
.dot { display: inline-block; width: 12px; height: 12px; border-radius: 50%; background: #e7e7e4; margin-right: 8px; vertical-align: -1px; }
.dot.answered { background: #a6b2c4; }
.dot.marked { background: #f2bf60; }
.qcard { padding: 0 24px; display: grid; grid-template-columns: repeat(5,minmax(0,1fr)); gap: 12px; }
.qnum { position: relative; padding: 0; height: 50px; font-size: 19px; border-color: var(--border); }
.qnum.answered { background: #e9edf1; color: var(--primary); border-color: transparent; }
.qnum.marked::after { content: ''; position: absolute; top: -3px; right: -3px; width: 10px; height: 10px; border-radius: 50%; background: #f2be5d; border: 1px solid white; }
.qnum.current { border: 2px solid var(--primary); color: var(--primary); }
.hint { margin: 20px 24px 24px; }
@media(max-width:1000px) {
  .exam-body { padding: 22px 16px; grid-template-columns: minmax(0,1fr) 294px; gap: 14px; }
  .paper-name :deep(small) { display: none; }
  .paper-name { gap: 12px; }
  .paper-name > span:last-child { padding-left: 12px; }
  .legend { gap: 12px; padding-inline: 14px; }
  .qcard { padding-inline: 14px; gap: 8px; }
}
@media(max-width:780px) {
  .exam-body { grid-template-columns: minmax(0,1fr); padding: 14px; }
  .card-panel { position: static; max-height: none; }
  .exam-bar { padding: 10px 14px; grid-template-columns: minmax(0,1fr) auto; gap: 6px; }
  .paper-name { grid-column: 1/-1; }
  .paper-name :deep(.brand) { font-size: 15px; }
  .paper-name :deep(.mark) { width: 24px; height: 24px; }
  .sync { font-size: 12px; gap: 4px; overflow-wrap: anywhere; }
  .tools { gap: 6px; }
  .countdown { gap: 4px; padding-inline: 6px; font-size: 12px; }
  .tools button { padding-inline: 10px; }
  .q-head, .q-foot { padding: 12px 14px; min-height: 56px; gap: 6px; }
  .q-head, .stem, .option { font-size: 16px; }
  .q-head button { font-size: 13px; padding-inline: 7px; }
  .question { padding: 16px 14px; }
  .option { min-height: 50px; gap: 10px; }
  .qnum { font-size: 16px; height: 44px; }
  .legend, .hint { font-size: 13px; }
}
@media(max-width:365px) {
  .exam-bar { padding-inline: 10px; }
  .countdown svg { display: none; }
  .sync i { display: none; }
}
</style>
