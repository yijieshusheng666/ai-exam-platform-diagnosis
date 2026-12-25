<template>
  <div>
    <h2 class="page-title">我的考试</h2>
    <div v-if="error" class="alert error">{{ error }}</div>

    <div class="card">
      <div class="row mb8">
        <select v-model="status" class="grow" style="max-width:200px" @change="load">
          <option value="">全部状态</option>
          <option value="PUBLISHED">已发布</option>
          <option value="IN_PROGRESS">作答中</option>
          <option value="GRADING">阅卷中</option>
          <option value="DIAGNOSED">已诊断</option>
          <option value="ARCHIVED">已归档</option>
        </select>
        <button class="link-action" @click="load"><Icon name="refresh" :size="15" /> 刷新</button>
      </div>

      <div v-if="!list.length && !loading" class="card">
        <EmptyState icon="exam" text="暂无考试" hint="教师发布考试后，会出现在这里" />
      </div>
      <table v-else>
        <thead>
          <tr>
            <th>考试</th><th>窗口</th><th>时长</th><th>题目/总分</th><th>状态</th><th>我的作答</th><th class="right">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="e in list" :key="e.id">
            <td>
              <div><strong>{{ e.title }}</strong></div>
              <div class="muted small">{{ e.paperTitle }}</div>
            </td>
            <td class="small nowrap">{{ e.startAt }}<br />~ {{ e.endAt }}</td>
            <td class="nowrap">{{ e.duration }} 分钟</td>
            <td class="nowrap">{{ e.questionCount }} 题 / {{ e.totalScore }} 分</td>
            <td><span class="tag" :class="tagOf(e.status)">{{ STATUS_LABEL[e.status] || e.status }}</span></td>
            <td>
              <span v-if="e.sessionStatus" class="tag" :class="e.sessionStatus === 'IN_PROGRESS' ? 'warn' : 'success'">
                {{ STATUS_LABEL[e.sessionStatus] || e.sessionStatus }}
              </span>
              <span v-else class="muted small">未开始</span>
            </td>
            <td class="right nowrap">
              <button v-if="!e.sessionId" class="primary small" :disabled="!canStart(e)" @click="start(e)">
                <Icon name="play" :size="13" />
                {{ canStart(e) ? '开始作答' : '未到时间' }}
              </button>
              <button v-else-if="e.sessionStatus === 'IN_PROGRESS'" class="primary small" @click="go(e)">
                <Icon name="play" :size="13" /> 继续作答
              </button>
              <button v-else class="small" @click="go(e)">查看</button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import api from '@/api'
import Icon from '@/components/Icon.vue'
import EmptyState from '@/components/EmptyState.vue'
import { STATUS_LABEL } from '@/stores/auth'

const router = useRouter()
const list = ref([])
const status = ref('')
const loading = ref(false)
const error = ref('')

function tagOf(s) {
  return { PUBLISHED: 'primary', IN_PROGRESS: 'warn', GRADING: 'primary', DIAGNOSED: 'success', ARCHIVED: '' }[s] || ''
}

function canStart(e) {
  return new Date(e.startAt.replace(' ', 'T')) <= new Date() && new Date(e.endAt.replace(' ', 'T')) >= new Date()
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    list.value = await api.get('/exams', { status: status.value })
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

async function start(e) {
  try {
    await api.post(`/exams/${e.id}/start`)
    router.push(`/student/exams/${e.id}/take`)
  } catch (err) {
    error.value = err.message
  }
}

function go(e) {
  router.push(`/student/exams/${e.id}/take`)
}

onMounted(load)
</script>
