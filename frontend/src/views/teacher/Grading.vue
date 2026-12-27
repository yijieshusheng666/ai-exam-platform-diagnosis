<template>
  <div>
    <div class="page-head">
      <div><h2 class="page-title">在线阅卷</h2><div class="muted">{{ queue.examTitle }} · 共 {{ queue.total }} 条，待评分 {{ queue.pendingCount }} 条</div></div>
      <div class="row">
        <router-link to="/teacher/exams">返回考试计划</router-link>
        <button @click="load">刷新</button>
      </div>
    </div>
    <div v-if="error" class="alert error">{{ error }}</div>
    <div v-if="msg" class="alert success">{{ msg }}</div>
    <div class="tabs">
      <button class="tab" :class="{ active: mode === 'BY_QUESTION' }" @click="mode = 'BY_QUESTION'; load()">按题阅卷</button>
      <button class="tab" :class="{ active: mode === 'BY_STUDENT' }" @click="mode = 'BY_STUDENT'; load()">按人阅卷</button>
      <div class="grow"></div>
      <label class="row gap8"><input type="checkbox" v-model="onlyPending" /> 只看待评分</label>
    </div>
    <div v-for="it in shown" :key="it.gradingId" class="card">
      <div class="row mb8">
        <span class="tag primary">第 {{ it.seq }} 题</span>
        <span class="tag">{{ it.typeLabel }}</span>
        <span class="tag">满分 {{ it.fullScore }}</span>
        <span class="tag">学生 {{ it.studentName }}</span>
        <span v-if="it.finalScore !== null" class="tag success">已评分 {{ it.finalScore }}</span>
        <span v-else class="tag warn">待评分</span>
      </div>

      <div class="stem mb8">{{ it.stem }}</div>
      <div v-if="it.options && it.options.length" class="mb8">
        <div v-for="o in it.options" :key="o.key" class="muted">{{ o.key }}. {{ o.content }}</div>
      </div>
      <div class="mb8"><strong>标准答案：</strong>{{ fmt(it.standardAnswer) }}</div>
      <div class="mb8"><strong>学生答案：</strong>{{ fmt(it.studentAnswer) || '（未作答）' }}</div>

      <!-- 主观题：要点比对表 -->
      <div v-if="it.type === 'SHORT'" class="mb8">
        <div class="row mb8">
          <strong>要点比对表</strong>
          <span class="tag" :class="it.aiStatus === 'SUCCEEDED' ? 'success' : 'warn'">
            {{ AI_STATUS_LABEL[it.aiStatus] || it.aiStatus }}
          </span>
          <span v-if="it.aiScore !== null" class="tag">模型建议总分 {{ it.aiScore }}</span>
        </div>
        <div v-if="it.aiStatus !== 'SUCCEEDED'" class="alert warn">
          模型建议不可用，该题转为纯人工评分。客观题判分不受影响。
        </div>
        <table class="compact" v-if="it.aiDetail && it.aiDetail.length">
          <thead><tr><th>评分要点</th><th>命中</th><th>建议分</th><th>判断理由</th><th>教师修正分</th></tr></thead>
          <tbody>
            <tr v-for="(p, i) in it.aiDetail" :key="i">
              <td data-label="评分要点">{{ p.point }}</td>
              <td data-label="命中"><span class="tag" :class="p.hit ? 'success' : 'danger'">{{ p.hit ? '命中' : '未命中' }}</span></td>
              <td data-label="建议分">{{ p.suggestScore }}</td>
              <td data-label="判断理由" class="small">{{ p.reason }}</td>
              <td data-label="教师修正分"><input :disabled="queue.scorePublished || auth.has('ACADEMIC_ADMIN')" v-model.number="p.adjustedScore" type="number" min="0" style="width:80px" /></td>
            </tr>
          </tbody>
        </table>
      </div>

      <div v-if="!queue.scorePublished && auth.has('TEACHER', 'RESEARCH_LEADER')" class="row">
        <div class="grow">
          <label class="small muted">最终分（以教师确认为准）</label>
          <input v-model.number="scores[it.gradingId]" type="number" min="0" :max="it.fullScore" step="0.5" />
        </div>
        <div class="grow">
          <label class="small muted">批注</label>
          <input v-model="comments[it.gradingId]" placeholder="可选" />
        </div>
        <button class="primary" @click="submit(it)">确认评分</button>
      </div>
    </div>

    <div v-if="!shown.length && !error" class="card">
      <EmptyState icon="grading" :text="queue.total ? '没有待评分的题目' : '暂无已提交的答卷'" :hint="queue.total ? '取消勾选「只看待评分」可查看全部评分记录' : '学生交卷后可在这里阅卷'" />
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import EmptyState from '@/components/EmptyState.vue'
import api from '@/api'
import { auth, AI_STATUS_LABEL } from '@/stores/auth'

const route = useRoute()
const examId = route.params.examId
const queue = ref({ items: [], total: 0, pendingCount: 0 })
const mode = ref('BY_QUESTION')
const onlyPending = ref(true)
const scores = reactive({})
const comments = reactive({})
const error = ref('')
const msg = ref('')

const shown = computed(() => onlyPending.value
  ? queue.value.items.filter((i) => i.finalScore === null)
  : queue.value.items)

function fmt(a) { return Array.isArray(a) ? a.join('、') : (a ?? '') }

async function load() {
  error.value = ''
  try {
    queue.value = await api.get(`/exams/${examId}/grading-queue`, { mode: mode.value })
    for (const it of queue.value.items) {
      for (const p of it.aiDetail || []) p.adjustedScore = p.suggestScore
      if (scores[it.gradingId] === undefined) {
        scores[it.gradingId] = it.finalScore ?? it.aiScore ?? it.autoScore ?? 0
      }
    }
  } catch (e) { error.value = e.message }
}

async function submit(it) {
  error.value = ''
  try {
    if (scores[it.gradingId] === '') throw new Error('请填写最终分')
    const body = {
      finalScore: Number(scores[it.gradingId]),
      comment: comments[it.gradingId] || null
    }
    if (it.type === 'SHORT' && it.aiDetail && it.aiDetail.length) {
      body.pointAdjustments = it.aiDetail.map(({point, adjustedScore}) => ({point, adjustedScore}))
    }
    const r = await api.put(`/gradings/${it.gradingId}`, body)
    msg.value = `已确认：最终分 ${r.finalScore}（模型建议 ${r.aiScore ?? '—'} 已留痕）`
    load()
  } catch (e) { error.value = e.message }
}

onMounted(load)
</script>
