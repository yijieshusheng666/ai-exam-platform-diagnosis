<template>
  <div>
    <div class="page-head">
      <div><h2 class="page-title">我的考试</h2><div class="muted">共 {{ shown.length }} 场考试 · 开始作答后将连续计时</div></div>
      <div class="row">
      <router-link v-if="query.examId" to="/student/exams">查看全部考试</router-link>
      <select v-model="filter" aria-label="筛选考试" style="max-width:180px">
        <option value="">全部考试</option>
        <option v-for="s in states" :key="s">{{ s }}</option>
      </select>
      <button :disabled="loading" @click="load">刷新</button>
      </div>
    </div>
    <div v-if="error" class="alert error" role="alert">{{ error }}</div>
    <div v-if="message" class="alert success" role="status">{{ message }}</div>
    <div v-if="loading" class="card">正在读取考试…</div>
    <EmptyState v-else-if="!shown.length && !error" icon="exam" text="暂无符合条件的考试" hint="教师发布考试后，可在这里开始作答" />
    <article v-for="e in shown" :key="e.id" class="card">
      <div class="row">
        <div class="grow">
          <div class="row gap8"><strong style="font-size:16px">{{ e.title }}</strong>
            <span class="tag" :class="e.scorePublished ? 'success' : 'primary'">{{ state(e) }}</span>
          </div>
          <div class="muted mt8">{{ e.questionCount }} 题 · 满分 {{ e.totalScore }} 分 · 作答 {{ e.duration }} 分钟</div>
          <div class="muted small">入场时间 {{ date(e.startAt) }} 至 {{ date(e.endAt) }}</div>
          <div v-if="e.sessionStatus === 'IN_PROGRESS'" class="small">个人截止时间 {{ date(e.sessionDeadlineAt) }}</div>
        </div>
        <button v-if="state(e) === '可作答'" class="primary" :disabled="busy" @click="start(e)">开始作答</button>
        <router-link v-if="state(e) === '作答中'" :to="'/student/exams/' + e.id + '/take'">继续作答</router-link>
        <template v-if="e.myScore != null">
          <strong class="score">{{ e.myScore }} 分</strong>
          <button @click="showScores(e)">成绩明细与复核</button>
          <router-link :to="{ path: '/student/report', query: { examId: e.id } }">学情报告</router-link>
        </template>
        <button v-if="e.submitType === 'AUTO' && !e.scorePublished && drafts(e).length && !makeup(e)"
          :disabled="busy || now >= time(e.endAt)" @click="apply(e)">
          {{ now >= time(e.endAt) ? '补交已截止' : '申请补交 ' + drafts(e).length + ' 题' }}
        </button>
      </div>
      <p v-if="makeup(e)">补交申请 · {{ statusLabel(makeup(e)) }}</p>
      <div v-if="selected?.id === e.id" class="details">
        <div v-for="q in scores" :key="q.questionId" class="line">
          <div>第 {{ q.seq }} 题 · {{ q.stem }}</div>
          <div class="row mt8">
            <b>{{ q.score }} / {{ q.fullScore }} 分</b>
            <span v-if="q.comment">{{ q.comment }}</span>
            <span v-if="review(q)" class="muted">复核 · {{ statusLabel(review(q)) }}</span>
            <button v-if="!review(q)" class="small" :disabled="busy" @click="apply(e, q)">申请复核</button>
          </div>
        </div>
      </div>
    </article>
  </div>
</template>

<script setup>
import { useRoute } from 'vue-router'
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'
import api from '@/api'
import { auth } from '@/stores/auth'
import { draftKey, readDraft, storeDraft } from '@/examDraft'
import EmptyState from '@/components/EmptyState.vue'

const router = useRouter()
const query = useRoute().query
const list = ref([])
const filter = ref('')
const error = ref('')
const message = ref('')
const loading = ref(false)
const busy = ref(false)
const selected = ref(null)
const scores = ref([])
const reviews = ref([])
const makeups = ref([])
const now = ref(Date.now())
const clock = setInterval(() => { now.value = Date.now() }, 1000)
onUnmounted(() => clearInterval(clock))
const states = ['作答中', '可作答', '未开始', '已交卷', '已出分', '已结束']
const time = s => Date.parse(s.replace(' ', 'T'))
const date = s => s.replace('T', ' ').slice(0, 16)
const key = e => draftKey(auth.user.id, e.sessionId)
const drafts = e => readDraft(key(e))
const makeup = e => makeups.value.find(m => m.sessionId === e.sessionId)
const review = q => reviews.value.find(r => r.sessionId === selected.value.sessionId && r.questionId === q.questionId)
const statusLabel = r => ({ PENDING: '待审核', APPROVED: '已通过', REJECTED: '已驳回' }[r.status] + ' ' + (r.reviewComment || ''))

function state(e) {
  if (e.sessionStatus === 'IN_PROGRESS') return now.value < time(e.sessionDeadlineAt) ? '作答中' : '已结束'
  if (e.sessionId) return e.scorePublished ? '已出分' : '已交卷'
  if (e.scorePublished || now.value >= time(e.endAt)) return '已结束'
  return now.value >= time(e.startAt) ? '可作答' : '未开始'
}
const shown = computed(() => list.value.filter(e => !query.examId || e.id === Number(query.examId)).filter(e => !filter.value || state(e) === filter.value)
  .sort((a, b) => states.indexOf(state(a)) - states.indexOf(state(b))))

async function load() {
  loading.value = true
  selected.value = null
  error.value = ''
  try {
    list.value = await api.get('/exams')
    reviews.value = await api.get('/score-reviews')
    makeups.value = await api.get('/makeup-requests')
  } catch (e) { error.value = e.message }
  finally { loading.value = false }
}

async function start(e) {
  if (!window.confirm('开始后将连续计时 ' + e.duration + ' 分钟，离开页面不会暂停。确认开始？')) return
  busy.value = true
  try {
    await api.post('/exams/' + e.id + '/start')
    await router.push('/student/exams/' + e.id + '/take')
  } catch (err) { error.value = err.message }
  finally { busy.value = false }
}

async function showScores(e) {
  if (selected.value?.id === e.id) { selected.value = null; return }
  try {
    scores.value = await api.get('/sessions/' + e.sessionId + '/scores')
    selected.value = e
  } catch (err) { error.value = err.message }
}

async function apply(e, q) {
  const reason = window.prompt(q ? '请说明第 ' + q.seq + ' 题的复核理由' : '请说明断网情况，系统将附上本机未同步的答案')
  if (!reason?.trim()) return
  busy.value = true
  try {
    const path = '/sessions/' + e.sessionId
    if (q) await api.post(path + '/score-review', { reason, questionId: q.questionId })
    else {
      await api.post(path + '/makeup-request', { reason, localAnswers: drafts(e) })
      storeDraft(key(e), new Map())
    }
    message.value = '申请已提交，请等待教师审核。'
    await load()
    if (q) await showScores(e)
  } catch (err) { error.value = err.message }
  finally { busy.value = false }
}
onMounted(load)
</script>

<style scoped>
.score { font-size: 22px; color: var(--primary-hover); }
.line { padding-top: 14px; border-top: 1px solid var(--border); margin-top: 14px; }
</style>
