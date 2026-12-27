<template>
  <div>
    <div class="page-head">
      <div><h2 class="page-title">题目审核</h2><div class="muted">待审核 {{ total }} 道 · 通过后可用于自动组卷</div></div>
      <button @click="load"><Icon name="refresh" :size="16" /> 刷新</button>
    </div>
    <div v-if="error" class="alert error">{{ error }}</div>
    <div v-if="msg" class="alert success">{{ msg }}</div>

    <div v-if="!list.length" class="card">
      <EmptyState icon="review" text="没有待审题目" hint="教师提交审核的题目会出现在这里" />
    </div>
    <div v-else>
      <div v-for="q in list" :key="q.id" class="card">
        <div class="row mb8">
          <span class="tag">#{{ q.id }}</span>
          <span class="tag">{{ q.typeLabel }}</span>
          <span class="tag">{{ q.difficultyLabel }}</span>
          <span class="muted small">创建人：{{ q.creatorName }}</span>
        </div>
        <div class="stem mb8">{{ q.stem }}</div>
        <div v-if="q.options && q.options.length" class="mb8">
          <div v-for="o in q.options" :key="o.key" class="muted">{{ o.key }}. {{ o.content }}</div>
        </div>
        <div class="row mb8">
          <span><strong>标准答案：</strong>{{ fmt(q.answer) }}</span>
        </div>
        <div v-if="q.analysis" class="muted small mb8">解析：{{ q.analysis }}</div>
        <div class="small mb8">
          <strong>知识点：</strong>
          <span v-for="k in q.knowledgePoints" :key="k.kpId" class="tag" :class="k.isPrimary ? 'primary' : ''">
            {{ k.name }}{{ k.isPrimary ? '（主）' : '' }}
          </span>
        </div>
        <div class="row">
          <input v-model="comments[q.id]" class="grow" placeholder="退回修改时必须填写退回意见" />
          <button class="primary" @click="review(q, true)">审核通过</button>
          <button class="secondary" @click="review(q, false)">退回修改</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import api from '@/api'
import Icon from '@/components/Icon.vue'
import EmptyState from '@/components/EmptyState.vue'

const list = ref([])
const total = ref(0)
const comments = ref({})
const error = ref('')
const msg = ref('')

function fmt(a) { return Array.isArray(a) ? a.join('、') : a }

async function load() {
  try {
    const r = await api.get('/questions', { status: 'PENDING_REVIEW', pageNo: 1, pageSize: 100 })
    list.value = r.records
    total.value = r.total
  } catch (e) { error.value = e.message }
}

async function review(q, approved) {
  error.value = ''
  const comment = comments.value[q.id] || ''
  if (!approved && !comment.trim()) {
    error.value = '退回修改必须填写退回意见'
    return
  }
  try {
    await api.post(`/questions/${q.id}/review`, { approved, comment })
    msg.value = approved ? `题目 #${q.id} 已审核通过，进入组卷池` : `题目 #${q.id} 已退回草稿并附意见`
    load()
  } catch (e) { error.value = e.message }
}

onMounted(load)
</script>
