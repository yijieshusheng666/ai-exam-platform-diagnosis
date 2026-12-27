<template>
  <div>
    <div class="page-head">
      <div><h2 class="page-title">错题本</h2><div class="muted">共 {{ total }} 道 · {{ pending }} 道待练，按知识点分组</div></div>
      <div class="row">
      <router-link v-if="query.examId" to="/student/wrong-items">当前仅显示本场错题 · 查看全部 →</router-link>
        <button @click="load">刷新</button>
        <button class="primary" @click="$router.push('/student/practice')">错题重练</button>
      </div>
    </div>
    <div v-if="error" class="alert error">{{ error }}</div>

    <div class="tabs">
      <button class="tab" :class="{ active: mastered === '' }" @click="setTab('')">全部</button>
      <button class="tab" :class="{ active: mastered === false }" @click="setTab(false)">待练</button>
      <button class="tab" :class="{ active: mastered === true }" @click="setTab(true)">已掌握</button>
    </div>

    <div v-for="(items, kp) in grouped" :key="kp" class="card">
      <div class="card-title">{{ kp }}（{{ items.length }} 题）</div>
      <table class="compact">
        <thead><tr><th>题目</th><th>错误归因</th><th>状态</th><th class="right">操作</th></tr></thead>
        <tbody>
          <tr v-for="it in items" :key="it.id">
            <td data-label="题目" style="max-width:420px"><span class="muted small">#{{ it.questionId }}</span></td>
            <td data-label="错误归因">{{ it.attribution || '—' }}</td>
            <td data-label="状态">
              <span class="tag" :class="it.masteredFlag ? 'success' : 'warn'">
                {{ it.masteredFlag ? '已掌握' : '待练' }}
              </span>
            </td>
            <td data-label="操作" class="right nowrap">
              <button class="small" @click="open(it)">详情</button>
              <button class="small" @click="toggle(it)">{{ it.masteredFlag ? '取消标记' : '标记已掌握' }}</button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <div v-if="!Object.keys(grouped).length && !loading" class="card">
      <EmptyState icon="wrong" text="暂无符合条件的错题" hint="阅卷完成后答错的题目会自动归集到这里" />
    </div>

    <ModalPanel v-if="detail" @close="detail = null">
      <div class="modal-title">错题详情</div>
      <div class="field"><label>题干</label><div class="stem">{{ detail.stem }}</div></div>
      <div v-if="detail.options" class="field">
        <label>选项</label>
        <div v-for="o in parseOptions(detail.options)" :key="o.key" class="muted">
          {{ o.key }}. {{ o.content }}
        </div>
      </div>
      <div class="field"><label>我的答案</label><div>{{ fmtAnswer(detail.myAnswer) || '未作答' }}</div></div>
      <div class="field"><label>标准答案</label><div>{{ fmtAnswer(detail.standardAnswer) }}</div></div>
      <div v-if="detail.analysis" class="field"><label>解析</label><div class="stem">{{ detail.analysis }}</div></div>
      <div v-if="detail.attribution" class="field"><label>错误归因</label><div>{{ detail.attribution }}</div></div>
      <div class="modal-footer"><button @click="detail = null">关闭</button></div>
    </ModalPanel>
  </div>
</template>

<script setup>
import ModalPanel from '@/components/ModalPanel.vue'
import { useRoute } from 'vue-router'
import { ref, computed, onMounted } from 'vue'
import api from '@/api'
import EmptyState from '@/components/EmptyState.vue'

const all = ref({})
const grouped = computed(() => Object.fromEntries(Object.entries(all.value).map(([key, items]) =>
  [key, items.filter(it => mastered.value === '' || !!it.masteredFlag === mastered.value)]
).filter(([, items]) => items.length)))
const total = ref(0)
const pending = ref(0)
const query = useRoute().query
const mastered = ref('')
const loading = ref(false)
const error = ref('')
const detail = ref(null)

function parseOptions(o) {
  if (Array.isArray(o)) return o
  try { return JSON.parse(o) } catch (e) { return [] }
}
function fmtAnswer(a) {
  return Array.isArray(a) ? a.join('、') : a
}

function setTab(v) {
  mastered.value = v
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const params = { examId: query.examId }
    const r = await api.get('/wrong-items', params)
    all.value = r.groupedByKp || {}
    total.value = r.total
    pending.value = r.pendingCount
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

async function open(it) {
  try {
    detail.value = await api.get(`/wrong-items/${it.id}`)
  } catch (e) {
    error.value = e.message
  }
}

async function toggle(it) {
  try {
    await api.put(`/wrong-items/${it.id}/mastered`, { mastered: !it.masteredFlag })
    load()
  } catch (e) {
    error.value = e.message
  }
}

onMounted(load)
</script>
