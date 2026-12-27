<template>
  <div>
    <h2 class="page-title">分层练习</h2>
    <div v-if="error" class="alert error">{{ error }}</div>
    <div v-if="msg" class="alert success">{{ msg }}</div>

    <div class="card">
      <div class="card-title">分层建议</div>
      <div class="alert info">
        分层按掌握度分为巩固层（薄弱与未掌握知识点较多，练基础题）、
        提升层（基本掌握为主，练中等题）、拓展层（已掌握为主，练较难题）。
        分层由系统建议、教师确认，不强制自动下发；系统不自动向学生展示分层标签。
      </div>
      <div class="row">
        <select v-model="studentId" class="grow" style="max-width:220px" @change="suggest(); loadList()">
          <option v-for="s in students" :key="s.id" :value="s.id">{{ s.realName }}（{{ s.username }}）</option>
        </select>
        <select v-model="examId" class="grow" style="max-width:300px" @change="suggest(); loadList()">
          <option value="">最近一次考试</option>
          <option v-for="e in exams" :key="e.id" :value="e.id">{{ e.title }}</option>
        </select>
        <select v-model.number="count" style="width:120px">
          <option :value="5">5 题</option>
          <option :value="10">10 题</option>
          <option :value="15">15 题</option>
        </select>
        <button class="primary" :disabled="!suggestion" @click="generate"><Icon name="layers" :size="15" /> 生成分层练习</button>
      </div>

      <div v-if="suggestion" class="mt16">
        <div class="grid-4">
          <div class="stat"><div class="label">建议分层</div><div class="value">{{ suggestion.suggestedLayerLabel }}</div></div>
          <div class="stat"><div class="label">目标难度</div><div class="value">{{ DIFFICULTY_LABEL[suggestion.targetDifficulty] }}</div></div>
          <div class="stat"><div class="label">薄弱占比</div><div class="value">{{ (suggestion.weakRatio * 100).toFixed(0) }}%</div></div>
          <div class="stat"><div class="label">知识点数</div><div class="value">{{ suggestion.knowledgePointCount }}</div></div>
        </div>
        <div class="muted small mt8">
          掌握度分布：{{ Object.entries(suggestion.masteryDistribution).map(([k, v]) => `${MASTERY_LABEL[k]} ${v}`).join('，') }}
        </div>
      </div>
    </div>

    <div class="card">
      <div class="card-title">分层练习列表</div>
      <EmptyState v-if="!list.length" icon="layers" text="暂无分层练习" hint="先选择学生生成系统建议的分层练习" />
      <table v-else>
        <thead><tr><th>编号</th><th>学生</th><th>分层</th><th>状态</th><th>总分</th><th>创建时间</th><th class="right">操作</th></tr></thead>
        <tbody>
          <tr v-for="p in list" :key="p.id">
            <td>#{{ p.id }}</td>
            <td>{{ nameOf(p.studentId) }}</td>
            <td><span class="tag">{{ LAYER_LABEL[p.layer] || p.layer }}</span></td>
            <td><span class="tag" :class="p.status === 'CONFIRMED' ? 'success' : 'warn'">
              {{ p.status === 'CONFIRMED' ? '已确认' : '待确认' }}
            </span></td>
            <td>{{ p.totalScore }}</td>
            <td class="small">{{ p.createdAt }}</td>
            <td class="right">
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

async function suggest() {
  error.value = ''
  suggestion.value = null
  if (!studentId.value) return
  try {
    suggestion.value = await api.get('/practice/layer-suggestion', {
      studentId: studentId.value, examId: examId.value || undefined
    })
  } catch (e) { error.value = e.message }
}

async function generate() {
  error.value = ''; msg.value = ''
  try {
    const r = await api.post('/practice/generate', {
      studentId: studentId.value, examId: examId.value || null, count: count.value
    })
    msg.value = `已生成分层练习 #${r.practice.id}（${LAYER_LABEL[r.practice.layer]}，${r.questionCount} 题），待教师确认后生效`
    loadList()
  } catch (e) { error.value = e.message }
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
    list.value = (await api.get('/practice', { studentId: studentId.value, practiceType: 'LAYERED' }))
  } catch (e) { /* 忽略 */ }
}

onMounted(async () => {
  await loadStudents()
  try { exams.value = (await api.get('/exams')).filter(e => e.scorePublished) } catch (e) { /* 忽略 */ }
  await suggest()
  loadList()
})
</script>
