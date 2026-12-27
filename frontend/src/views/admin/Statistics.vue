<template>
  <div>
    <h2 class="page-title">教务统计</h2>
    <div v-if="error" class="alert error">{{ error }}</div>

    <div class="card">
      <div class="row mb8">
        <select v-model="examId" class="grow" style="max-width:320px" @change="load">
          <option value="">全部考试</option>
          <option v-for="e in exams" :key="e.id" :value="e.id">{{ e.title }}</option>
        </select>
        <select v-model="classId" class="grow" style="max-width:220px" @change="load">
          <option value="">全部班级</option>
          <option v-for="c in classes" :key="c.id" :value="c.id">{{ c.name }}</option>
        </select>
        <button class="link-action" @click="load"><Icon name="refresh" :size="15" /> 刷新</button>
      </div>
      <div v-if="stat" class="row">
        <span class="tag">考试 {{ stat.examCount }} 场</span>
        <span class="tag">会话 {{ stat.sessionCount }} 个</span>
      </div>
    </div>

    <div v-if="stat">
      <div class="grid-2">
        <div class="card">
          <div class="card-title">维度一 · 按班级</div>
          <table>
            <thead><tr><th>班级</th><th>会话</th><th>已交</th><th>平均分</th><th>最高</th><th>最低</th></tr></thead>
            <tbody>
              <tr v-for="r in stat.byClass" :key="r.id">
                <td>{{ r.name }}</td><td>{{ r.sessionCount }}</td><td>{{ r.submittedCount }}</td>
                <td>{{ r.avgScore }}</td><td>{{ r.maxScore }}</td><td>{{ r.minScore }}</td>
              </tr>
            </tbody>
          </table>
        </div>

        <div class="card">
          <div class="card-title">维度二 · 按学科</div>
          <table>
            <thead><tr><th>学科</th><th>会话</th><th>已交</th><th>平均分</th></tr></thead>
            <tbody>
              <tr v-for="r in stat.bySubject" :key="r.id">
                <td>{{ r.name }}</td><td>{{ r.sessionCount }}</td><td>{{ r.submittedCount }}</td><td>{{ r.avgScore }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <div class="card">
        <div class="card-title">维度三 · 按知识点（平均掌握度由低到高）</div>
        <table>
          <thead><tr><th>知识点</th><th>学生数</th><th>平均掌握度</th><th>低置信人数</th></tr></thead>
          <tbody>
            <tr v-for="r in stat.byKnowledgePoint" :key="r.kpId">
              <td>{{ r.kpName }}</td><td>{{ r.studentCount }}</td>
              <td>{{ r.avgMastery }}</td><td>{{ r.lowConfidenceCount }}</td>
            </tr>
          </tbody>
        </table>
      </div>

      <div class="card">
        <div class="card-title">维度四 · 按考试</div>
        <table>
          <thead><tr><th>考试</th><th>状态</th><th>会话</th><th>已交</th><th>平均分</th></tr></thead>
          <tbody>
            <tr v-for="r in stat.byExam" :key="r.examId">
              <td>{{ r.title }}</td>
              <td><span class="tag">{{ STATUS_LABEL[r.status] || r.status }}</span></td>
              <td>{{ r.sessionCount }}</td><td>{{ r.submittedCount }}</td><td>{{ r.avgScore }}</td>
            </tr>
          </tbody>
        </table>
      </div>

      <div class="grid-2">
        <div class="card">
          <div class="card-title">维度五 · 分数段分布（百分制）</div>
          <div v-for="(v, k) in stat.scoreBands" :key="k" class="row mb8">
            <span style="width:80px">{{ k }}</span>
            <div class="bar grow"><i :style="{ width: bandPct(v) + '%' }"></i></div>
            <span class="nowrap" style="width:50px;text-align:right">{{ v }} 人</span>
          </div>
        </div>
        <div class="card">
          <div class="card-title">维度六 · 提交方式分布</div>
          <div v-for="(v, k) in stat.submitTypes" :key="k" class="row mb8">
            <span style="width:100px">{{ k }}</span>
            <div class="bar grow"><i :style="{ width: bandPct(v) + '%' }"></i></div>
            <span class="nowrap" style="width:50px;text-align:right">{{ v }} 人</span>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import api from '@/api'
import { STATUS_LABEL } from '@/stores/auth'
import Icon from '@/components/Icon.vue'
import EmptyState from '@/components/EmptyState.vue'

const exams = ref([])
const classes = ref([])
const examId = ref('')
const classId = ref('')
const stat = ref(null)
const error = ref('')

function bandPct(v) {
  const arr = Object.values(stat.value.scoreBands).concat(Object.values(stat.value.submitTypes))
  const max = Math.max(1, ...arr)
  return (v / max) * 100
}

async function load() {
  error.value = ''
  try {
    stat.value = await api.get('/statistics', {
      examId: examId.value || undefined, classId: classId.value || undefined
    })
  } catch (e) { error.value = e.message; stat.value = null }
}

onMounted(async () => {
  try {
    exams.value = await api.get('/exams')
    classes.value = await api.get('/organizations/classes')
  } catch (e) { /* 忽略 */ }
  load()
})
</script>
