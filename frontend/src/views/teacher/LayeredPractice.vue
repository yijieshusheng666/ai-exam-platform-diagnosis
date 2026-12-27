<template>
  <div>
    <div class="page-head">
      <div><h2 class="page-title">分层练习</h2><div class="muted">根据学情生成练习，教师确认后学生才可作答</div></div>
      <button class="primary" :disabled="!suggestion || generating" @click="generate"><Icon name="plus" :size="16" /> {{ generating ? '生成中…' : '生成分层练习' }}</button>
    </div>
    <div v-if="error" class="alert error">{{ error }}</div>
    <div v-if="msg" class="alert success">{{ msg }}</div>

    <div class="row mb16">
        <select aria-label="选择学生" v-model="studentId" class="grow" style="max-width:220px" @change="suggest(); loadList()">
          <option v-for="s in students" :key="s.id" :value="s.id">{{ s.realName }}（{{ s.username }}）</option>
        </select>
        <select aria-label="考试" v-model="examId" class="grow" style="max-width:300px" @change="suggest(); loadList()">
          <option value="">最近一次考试</option>
          <option v-for="e in exams" :key="e.id" :value="e.id">{{ e.title }}</option>
        </select>
        <select aria-label="题量" v-model.number="count" style="width:120px">
          <option :value="5">5 题</option>
          <option :value="10">10 题</option>
          <option :value="15">15 题</option>
        </select>
    </div>

    <div v-if="suggestion" class="mb16">
        <div class="metrics">
          <div class="metric card"><span>建议分层</span><strong>{{ suggestion.suggestedLayerLabel }}</strong><small>巩固、提升或拓展</small></div>
          <div class="metric card"><span>目标难度</span><strong>{{ DIFFICULTY_LABEL[suggestion.targetDifficulty] }}</strong><small>按掌握情况推荐</small></div>
          <div class="metric card"><span>薄弱占比</span><strong>{{ (suggestion.weakRatio * 100).toFixed(0) }}%</strong><small>薄弱及未掌握项</small></div>
          <div class="metric card"><span>知识点数</span><strong>{{ suggestion.knowledgePointCount }}</strong><small>本次诊断覆盖范围</small></div>
        </div>
        <div class="muted small mt8">
          掌握度分布：{{ Object.entries(suggestion.masteryDistribution).map(([k, v]) => `${MASTERY_LABEL[k]} ${v}`).join('，') }}
        </div>
    </div>

    <div class="card">
      <div class="card-title">分层练习列表</div>
      <EmptyState v-if="!list.length" icon="layers" text="暂无分层练习" hint="先选择学生生成系统建议的分层练习" />
      <table class="compact" v-else>
        <thead><tr><th>编号</th><th>学生</th><th>分层</th><th>状态</th><th>总分</th><th>创建时间</th><th class="right">操作</th></tr></thead>
        <tbody>
          <tr v-for="p in list" :key="p.id">
            <td data-label="编号">#{{ p.id }}</td>
            <td data-label="学生">{{ nameOf(p.studentId) }}</td>
            <td data-label="分层"><span class="tag">{{ LAYER_LABEL[p.layer] || p.layer }}</span></td>
            <td data-label="状态"><span class="tag" :class="p.status === 'CONFIRMED' ? 'success' : 'warn'">
              {{ p.status === 'CONFIRMED' ? '已确认' : '待确认' }}
            </span></td>
            <td data-label="总分">{{ p.totalScore }}</td>
            <td data-label="创建时间" class="small">{{ p.createdAt }}</td>
            <td data-label="操作" class="right">
              <button v-if="p.status !== 'CONFIRMED'" class="small primary" @click="confirm(p)">确认生效</button>
              <span v-else class="muted small">已确认</span>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import api from '@/api'
import { MASTERY_LABEL, LAYER_LABEL, DIFFICULTY_LABEL } from '@/stores/auth'
import Icon from '@/components/Icon.vue'
import EmptyState from '@/components/EmptyState.vue'

const students = ref([])
const exams = ref([])
const list = ref([])
const studentId = ref(null)
const examId = ref('')
const count = ref(5)
const suggestion = ref(null)
const generating = ref(false)
const error = ref('')
const msg = ref('')

function nameOf(id) {
  const s = students.value.find((x) => x.id === id)
  return s ? s.realName : id
}

async function loadStudents() {
  try {
    const r = await api.get('/users', { role: 'STUDENT', pageNo: 1, pageSize: 200 })
    students.value = r.records
    studentId.value = students.value[0]?.id
  } catch (e) { error.value = e.message }
}

let request = 0
async function suggest() {
  const id = ++request
  error.value = ''
  suggestion.value = null
  if (!studentId.value) return
  try {
    const result = await api.get('/practice/layer-suggestion', {
      studentId: studentId.value, examId: examId.value || undefined
    })
    if (id === request) suggestion.value = result
  } catch (e) { if (id === request) error.value = e.message }
}

async function generate() {
  generating.value = true
  error.value = ''; msg.value = ''
  try {
    const r = await api.post('/practice/generate', {
      studentId: studentId.value, examId: examId.value || null, count: count.value
    })
    msg.value = `已生成分层练习 #${r.practice.id}（${LAYER_LABEL[r.practice.layer]}，${r.questionCount} 题），待教师确认后生效`
    loadList()
  } catch (e) { error.value = e.message }
  finally { generating.value = false }
}

async function confirm(p) {
  try {
    await api.post(`/practice/${p.id}/confirm`)
    msg.value = `练习 #${p.id} 已确认生效`
    loadList()
  } catch (e) { error.value = e.message }
}

async function loadList() {
  if (!studentId.value) return
  try {
    const student = studentId.value
    list.value = []
    const rows = await api.get('/practice', { studentId: student, practiceType: 'LAYERED' })
    if (student === studentId.value) list.value = rows
  } catch (e) { error.value = e.message }
}

onMounted(async () => {
  await loadStudents()
  try { exams.value = (await api.get('/exams')).filter(e => e.scorePublished) } catch (e) { /* 忽略 */ }
  await suggest()
  loadList()
})
</script>
