<template>
  <div>
    <div class="page-head">
      <div><h2 class="page-title">我的练习</h2><div class="muted">共 {{ list.length }} 份练习 · 错题重练与教师下发的分层练习</div></div>
      <router-link to="/student/wrong-items">查看错题本 →</router-link>
    </div>
    <div v-if="error" class="alert error">{{ error }}</div>
    <div v-if="msg" class="alert success">{{ msg }}</div>

    <div class="card">
      <div class="card-title">错题重练</div>
      <div class="row">
        <select aria-label="知识点" v-model="kpId" class="grow" style="max-width:260px">
          <option value="">按全部错题知识点</option>
          <option v-for="k in kps" :key="k.kpId" :value="k.kpId">{{ k.kpName }}</option>
        </select>
        <select aria-label="题量" v-model.number="count" style="width:140px">
          <option :value="5">5 题</option>
          <option :value="8">8 题</option>
          <option :value="10">10 题</option>
        </select>
        <button class="primary" @click="genRetry">生成重练卷</button>
      </div>
      <div class="muted small mt8">
        题量默认五至十道，优先选择同知识点、同难度、未做过的题目；题量不足时回退到同章节其他知识点。
      </div>
    </div>

    <div class="card">
      <div class="card-title">练习列表</div>
      <EmptyState v-if="!list.length" icon="practice" text="暂无练习" hint="可在上方按知识点生成错题重练卷" />
      <table class="compact" v-else>
        <thead><tr><th>编号</th><th>类型</th><th>状态</th><th>总分</th><th>创建时间</th><th class="right">操作</th></tr></thead>
        <tbody>
          <tr v-for="p in list" :key="p.id">
            <td data-label="编号">#{{ p.id }}</td>
            <td data-label="类型"><span class="tag">{{ p.practiceType === 'RETRY' ? '错题重练' : '分层练习' }}</span></td>
            <td data-label="状态"><span class="tag" :class="p.status === 'CONFIRMED' ? 'success' : 'warn'">{{ p.status === 'CONFIRMED' ? '已确认' : '待教师确认' }}</span></td>
            <td data-label="总分">{{ p.totalScore }} 分</td>
            <td data-label="创建时间" class="small">{{ p.createdAt }}</td>
            <td data-label="操作" class="right"><button class="link-action" @click="open(p)">作答</button></td>
          </tr>
        </tbody>
      </table>
    </div>

    <ModalPanel v-if="detail" @close="detail = null">
      <div v-if="error" class="alert error">{{ error }}</div>
      <div v-if="msg" class="alert info">{{ msg }}</div>
      <div class="modal-title">练习 #{{ detail.id }}</div>
      <div v-for="q in detail.questions" :key="q.questionId" class="card">
        <div class="row mb8">
          <span class="tag primary">第 {{ q.seq }} 题</span>
          <span class="tag">{{ q.typeLabel }}</span>
          <span class="tag">{{ q.score }} 分</span>
          <span v-if="q.myScore !== null && q.myScore !== undefined" class="tag success">得分 {{ q.myScore }}</span>
        </div>
        <div class="stem mb8">{{ q.stem }}</div>
        <div v-if="q.options && q.options.length">
          <button :aria-pressed="sel(q,o.key)" v-for="o in q.options" :key="o.key" class="option"
            :class="{ selected: sel(q, o.key) }" @click="choose(q, o.key)">
            <span class="key">{{ o.key }}.</span><span>{{ o.content }}</span>
          </button>
        </div>
        <div v-else-if="q.type === 'BLANK'">
          <input v-model="ans[q.questionId]" placeholder="请填写答案" />
        </div>
        <div v-else><textarea v-model="ans[q.questionId]"></textarea></div>

        <div v-if="q.standardAnswer !== null && q.standardAnswer !== undefined" class="alert info mt8">
          标准答案：{{ fmt(q.standardAnswer) }}
          <div v-if="q.analysis" class="mt8">解析：{{ q.analysis }}</div>
        </div>
      </div>
      <div class="modal-footer">
        <button @click="detail = null">关闭</button>
        <button class="primary" @click="submitAll">提交并查看结果</button>
      </div>
    </ModalPanel>
  </div>
</template>

<script setup>
import ModalPanel from '@/components/ModalPanel.vue'
import { useRoute } from 'vue-router'
import { ref, onMounted } from 'vue'
import api from '@/api'
import Icon from '@/components/Icon.vue'
import EmptyState from '@/components/EmptyState.vue'

const query = useRoute().query
const list = ref([])
const kps = ref([])
const kpId = ref('')
const count = ref(5)
const detail = ref(null)
const ans = ref({})
const error = ref('')
const msg = ref('')

function fmt(a) { return Array.isArray(a) ? a.join('、') : a }
function sel(q, key) {
  const v = ans.value[q.questionId]
  return Array.isArray(v) ? v.includes(key) : v === key
}
function choose(q, key) {
  if (q.type === 'MULTI') {
    const a = Array.isArray(ans.value[q.questionId]) ? [...ans.value[q.questionId]] : []
    const i = a.indexOf(key)
    if (i >= 0) a.splice(i, 1); else a.push(key)
    ans.value[q.questionId] = a.sort()
  } else {
    ans.value[q.questionId] = key
  }
}

async function load() {
  try {
    list.value = await api.get('/practice')
  } catch (e) { error.value = e.message }
}
async function loadKps() {
  try {
    const r = await api.get('/wrong-items')
    kps.value = (r.items || []).reduce((acc, it) => {
      if (!acc.find((x) => x.kpId === it.kpId)) acc.push({ kpId: it.kpId, kpName: it.kpName })
      return acc
    }, [])
  } catch (e) { /* 忽略 */ }
}

async function genRetry() {
  error.value = ''; msg.value = ''
  try {
    const r = await api.post('/practice/retry', {
      kpId: kpId.value || null, count: count.value
    })
    msg.value = `已生成重练卷 #${r.practice.id}，共 ${r.questionCount} 题${r.fallbackUsed ? '（题量不足，已回退到同章节其他知识点）' : ''}`
    load()
  } catch (e) { error.value = e.message }
}

async function open(p) {
  try {
    detail.value = await api.get(`/practice/${p.id}`)
    ans.value = {}
    for (const q of detail.value.questions) {
      if (q.myAnswer !== null && q.myAnswer !== undefined) ans.value[q.questionId] = q.myAnswer
    }
  } catch (e) { error.value = e.message }
}

async function submitAll() {
  try {
    const r = await api.post(`/practice/${detail.value.id}/answers`, ans.value)
    msg.value = `已提交：客观题得分 ${r.objectiveScore}，共判分 ${r.gradedCount} 题。${r.note || ''}`
    await open(detail.value)
    load()
  } catch (e) { error.value = e.message }
}

onMounted(async () => {
  loadKps()
  await load()
  const selected = list.value.find(p => p.id === Number(query.id))
  if (selected) await open(selected)
})
</script>
