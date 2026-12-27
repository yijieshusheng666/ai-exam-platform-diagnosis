<template>
  <div class="card">
    <div class="card-title">补交与成绩复核 <span class="tag">{{ requests.length }} 项待审核</span></div>
    <div v-if="error" class="alert error">{{ error }}</div>
    <div v-for="r in requests" :key="r.kind + r.id" class="request">
      <div class="row">
        <span class="tag primary">{{ r.kind === 'score-reviews' ? '成绩复核' : '超时补交' }}</span>
        <strong>{{ exams.find(e => e.id === r.examId)?.title }}</strong>
        <span>{{ r.studentName }} · {{ r.createdAt.replace('T', ' ') }}</span>
      </div>
      <p>{{ r.reason }}</p>
      <div v-if="r.questionId">
        <p>{{ r.item?.stem }} · 原得分 {{ r.oldScore }} / {{ r.item?.fullScore }}</p>
        <p>学生作答　{{ r.item?.studentAnswer ?? '未答' }}　参考答案　{{ r.item?.standardAnswer }}</p>
        <label>核定分数 <input v-model.number="r.newScore" type="number" min="0" :max="r.item?.fullScore" step="0.01" style="width:120px" /></label>
      </div>
      <div v-else v-for="a in r.answers" :key="a.questionId">
        题目 #{{ a.questionId }} · 补交答案（学生卷面顺序）{{ a.content ?? '未答' }}
      </div>
      <div class="row mt8">
        <input v-model="r.comment" class="grow" placeholder="审核意见" aria-label="审核意见" />
        <button :disabled="busy" @click="handle(r, false)">驳回</button>
        <button :disabled="busy" class="primary" @click="handle(r, true)">通过</button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import api from '@/api'

defineProps({ exams: Array })
const emit = defineEmits(['processed'])
const busy = ref(false)
const requests = ref([])
const error = ref('')

async function load() {
  try {
    const queue = []
    const previews = new Map()
    for (const kind of ['makeup-requests', 'score-reviews']) {
      const rows = await api.get('/' + kind, { status: 'PENDING' })
      for (const r of rows) {
        const base = '/exams/' + r.examId
        if (!previews.has(r.examId)) previews.set(r.examId, (await api.get(base + '/score-preview')).rows)
        const studentName = previews.get(r.examId).find(s => s.sessionId === r.sessionId)?.studentName
        const item = r.questionId && (await api.get(base + '/grading-queue', {
          questionId: r.questionId, studentId: r.studentId
        })).items[0]
        queue.push({ ...r, kind, item, studentName, answers: JSON.parse(r.localAnswers || '[]'), newScore: r.oldScore })
      }
    }
    requests.value = queue
  } catch (e) { error.value = e.message }
}

async function handle(r, approved) {
  if (!window.confirm(approved ? '确认通过并重新计算成绩？' : '确认驳回申请？')) return
  busy.value = true
  error.value = ''
  try {
    await api.put('/' + r.kind + '/' + r.id, {
      approved, comment: r.comment, newScore: approved && r.questionId ? r.newScore : null
    })
    requests.value = requests.value.filter(x => x !== r)
    emit('processed')
  } catch (e) { error.value = e.message }
  finally { busy.value = false }
}
onMounted(load)
</script>

<style scoped>
.request { padding: 12px 0; border-top: 1px solid var(--border); }
</style>
