<template>
  <div>
    <div class="page-head">
      <div>
        <h2 class="page-title">题库维护</h2>
        <div class="muted">共 {{ page.total.toLocaleString() }} 道试题 · 支持按知识点和难度筛选</div>
      </div>
      <div class="row">
        <button @click="openImport">导入试题</button>
        <button class="primary" @click="openCreate"><Icon name="plus" :size="16" /> 新建试题</button>
      </div>
    </div>
    <div v-if="error && !editing && !importing" class="alert error" role="alert">{{ error }}</div>
    <div v-if="msg" class="alert success" role="status">{{ msg }}</div>
    <div class="filters">
      <div class="tabs">
        <button class="tab" :class="{ active: !filters.type }" @click="filters.type = ''; reset()">
          全部 <span v-if="!filters.type" class="tag primary">{{ page.total.toLocaleString() }}</span>
        </button>
        <button v-for="(v,k) in QUESTION_TYPE_LABEL" :key="k" class="tab" :class="{ active: filters.type === k }"
          @click="filters.type = k; reset()">{{ v }}</button>
      </div>
      <div class="row gap8">
        <button class="ghost" aria-label="搜索题干" :aria-expanded="searching" @click="toggleSearch"><Icon name="search" :size="17" /></button>
        <select v-model="filters.difficulty" aria-label="难度" @change="reset">
          <option value="">全部难度</option>
          <option v-for="(v,k) in DIFFICULTY_LABEL" :key="k" :value="k">{{ v }}</option>
        </select>
        <select v-model="filters.status" aria-label="状态" @change="reset">
          <option value="">全部状态</option>
          <option value="DRAFT">草稿</option><option value="PENDING_REVIEW">待审核</option>
          <option value="PUBLISHED">已发布</option><option value="DISABLED">已停用</option>
        </select>
        <select v-model="filters.kpId" aria-label="知识点筛选" @change="reset">
          <option value="">知识点筛选</option>
          <option v-for="k in kps" :key="k.id" :value="k.id">{{ k.name }}</option>
        </select>
      </div>
    </div>
    <form v-if="searching" class="row mb16" @submit.prevent="reset">
      <input ref="searchInput" class="grow" v-model.trim="filters.keyword" placeholder="题干关键词" aria-label="题干关键词" />
      <button class="primary">查询</button><button type="button" @click="toggleSearch">清除</button>
    </form>
    <div v-if="selected.length" class="row mb16">
      已选 {{ selected.length }} 道 <button @click="preview = true">预览所选试题</button><button @click="selected = []">取消选择</button>
    </div>
    <div class="card bank" :aria-busy="loading">
      <EmptyState v-if="!page.records.length" icon="bank" :text="loading ? '正在读取题库…' : '没有符合条件的题目'"
        hint="可调整筛选条件，或点击「新建试题」新增" />
      <div class="scroll-table" v-else>
        <table>
          <thead>
            <tr>
              <th class="check"><input type="checkbox" aria-label="全选本页" :checked="selected.length === page.records.length"
                :indeterminate="!!selected.length && selected.length < page.records.length"
                @change="selected = $event.target.checked ? page.records.map(q => q.id) : []" /></th>
              <th><span class="desktop-only">题干预览</span><span class="mobile-only">全选本页</span></th><th>题型</th><th>知识点</th><th>难度</th><th>状态</th><th class="right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="q in page.records" :key="q.id" :class="{ picked: selected.includes(q.id) }">
              <td class="check"><input type="checkbox" :aria-label="'选择题目 ' + q.id" v-model="selected" :value="q.id" /></td>
              <td><div class="excerpt" :title="q.stem">{{ q.stem }}</div></td>
              <td><span class="tag primary" :class="q.type">{{ q.typeLabel }}</span></td>
              <td><div class="excerpt">{{ q.knowledgePoints.map(k => k.name).join(' · ') }}</div></td>
              <td class="nowrap"><i class="dot" :class="{ medium: q.difficulty === 3, hard: q.difficulty > 3 }"></i>{{ q.difficultyLabel }}</td>
              <td><span class="tag" :class="statusTag(q.status)">{{ q.statusLabel }}</span></td>
              <td class="right nowrap">
                <button v-if="canEdit(q)" class="link-action" @click="openEdit(q)">编辑</button>
                <button v-if="q.status === 'DRAFT' && q.creatorId === auth.user.id" class="link-action" @click="submitReview(q)">{{ auth.user.noReviewPublish ? '发布' : '送审' }}</button>
                <button class="link-action" @click="openEdit(q,true)">详情</button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <PageBar :total="page.total" :page="pageNo" :size="pageSize" @change="changePage" />
    </div>
    <ModalPanel v-if="preview" @close="preview = false">
      <h3 class="modal-title">所选试题 · {{ selected.length }} 道</h3>
      <article v-for="q in page.records.filter(q => selected.includes(q.id))" :key="q.id" class="card">
        <div class="stem">{{ q.typeLabel }} · {{ q.stem }}</div>
        <div v-for="o in q.options" :key="o.key">{{ o.key }}. {{ o.content }}</div>
      </article>
      <div class="modal-footer"><button @click="preview = false">关闭</button></div>
    </ModalPanel>

    <!-- 录入 / 修改 -->
    <ModalPanel v-if="editing" @close="editing = null">
      <div class="modal-title">{{ editing.readonly ? '试题详情' : editing.id ? '编辑试题' : '新建试题' }} {{ editing.id ? '#' + editing.id : '' }}</div>
      <div v-if="editing.sourceRow" class="muted mb16">
        创建人 · {{ editing.sourceRow.creatorName }}　{{ editing.sourceRow.statusLabel }}
        <div v-if="editing.sourceRow.reviewComment" class="alert warn">{{ editing.sourceRow.reviewComment }}</div>
      </div>
      <article v-if="editing.readonly">
        <div class="row mb16">
          <span class="tag primary">{{ editing.sourceRow.typeLabel }}</span>
          <span class="tag">{{ editing.sourceRow.difficultyLabel }}</span>
          <span v-for="kp in editing.sourceRow.knowledgePoints" :key="kp.kpId">{{ kp.name }}{{ kp.isPrimary ? '（主）' : '' }}</span>
        </div>
        <div class="stem card-title">{{ editing.stem }}</div>
        <div v-for="o in editing.options" :key="o.key" class="stem mb8">{{ o.key }}. {{ o.content }}</div>
        <div class="answer-box">
          <b>标准答案</b><div class="stem">{{ editing.answerText || '—' }}</div>
          <template v-if="editing.analysis"><b>解析</b><div class="stem">{{ editing.analysis }}</div></template>
          <template v-if="editing.sourceRow.scoringPoints?.length">
            <b>评分要点</b>
            <div v-for="(point, i) in editing.sourceRow.scoringPoints" :key="i" class="row gap8">
              <span class="grow">{{ point.point }}</span><span class="muted">{{ point.score }} 分</span>
            </div>
          </template>
        </div>
        <div class="muted small mt16">来源 · {{ editing.source || '未标注' }}　认知层次 · {{ editing.cognitiveLevel || '未标注' }}　区分度 · {{ editing.discrimination === '' ? '未标注' : editing.discrimination }}</div>
      </article>
      <template v-else>
        <div class="grid-2">
          <div class="field">
            <label>题型</label>
            <select v-model="editing.type">
              <option v-for="(v, k) in QUESTION_TYPE_LABEL" :key="k" :value="k">{{ v }}</option>
            </select>
          </div>
          <div class="field">
            <label>难度</label>
            <select v-model.number="editing.difficulty">
              <option v-for="(v, k) in DIFFICULTY_LABEL" :key="k" :value="Number(k)">{{ v }}</option>
            </select>
          </div>
        </div>
        <div class="field"><label>题干</label><textarea v-model="editing.stem" rows="3"></textarea></div>

        <div v-if="needOptions" class="field">
          <label>选项</label>
          <div v-for="(o, i) in editing.options" :key="i" class="row mb8">
            <input v-model="o.key" style="width:60px" />
            <input v-model="o.content" class="grow" />
            <button class="small" @click="editing.options.splice(i, 1)">删除</button>
          </div>
          <button class="small" @click="addOption">添加选项</button>
        </div>

        <div class="field">
          <label>标准答案（判断题填 T 或 F，多选与填空用英文逗号分隔多项）</label>
          <input v-model="editing.answerText" />
        </div>
        <div class="field"><label>解析</label><textarea v-model="editing.analysis"></textarea></div>

        <div v-if="editing.type === 'SHORT'" class="field">
          <label>评分要点（格式：要点文本:分值，用 | 分隔多条）</label>
          <input v-model="editing.pointsText" placeholder="写出周期公式:6|代入 ω=2 得 T=π:6" />
        </div>

        <div class="grid-2">
          <div class="field"><label>认知层次</label><input v-model="editing.cognitiveLevel" /></div>
          <div class="field"><label>来源</label><input v-model="editing.source" /></div>
        </div>
        <div class="grid-2">
          <div class="field"><label>区分度</label><input v-model="editing.discrimination" /></div>
          <div class="field">
            <label>主知识点</label>
            <select v-model="editing.primaryKpId">
              <option v-for="k in kps" :key="k.id" :value="k.id">{{ k.name }}</option>
            </select>
          </div>
        </div>
        <div class="field">
          <label>关联知识点（可多选，必须包含主知识点）</label>
          <div class="row">
            <label v-for="k in kps" :key="k.id" class="row gap8" style="width:auto">
              <input type="checkbox" style="width:auto" :value="k.id" v-model="editing.kpIds" /> {{ k.name }}
            </label>
          </div>
        </div>
      </template>
      <div class="modal-footer">
        <span v-if="error" role="alert" class="form-error">{{ error }}</span>
        <button @click="editing = null">关闭</button>
        <button v-if="editing.readonly && editing.sourceRow.status === 'DRAFT' && editing.sourceRow.creatorId === auth.user.id" class="primary" @click="submitReview(editing.sourceRow)">{{ auth.user.noReviewPublish ? '直接发布' : '提交审核' }}</button>
        <button v-if="editing.readonly && editing.sourceRow.status === 'PUBLISHED' && (auth.has('RESEARCH_LEADER') || editing.sourceRow.creatorId === auth.user.id)" @click="disable(editing.sourceRow)">停用</button>
        <button v-if="!editing.readonly" class="primary" @click="save">保存</button>
      </div>
    </ModalPanel>

    <!-- 批量导入 -->
    <ModalPanel v-if="importing" @close="importing = null">
      <div class="modal-title">批量导入题目</div>
      <div class="alert info">
        按模板导入，导入前逐行校验；错误数据不入库并逐行提示原因。文件大小上限 10MB。
      </div>
      <div v-if="error" class="alert error">{{ error }}</div>
      <button class="mb8" @click="downloadTemplate">下载模板</button>
      <input type="file" accept=".xlsx,.xls" @change="onFile" />
      <div v-if="importResult" class="mt16">
        <div class="alert" :class="importResult.failCount ? 'warn' : 'success'">
          共 {{ importResult.total }} 行，成功入库 {{ importResult.successCount }} 题，失败 {{ importResult.failCount }} 条
        </div>
        <table v-if="importResult.errors.length">
          <thead><tr><th>行号</th><th>失败原因</th></tr></thead>
          <tbody>
            <tr v-for="e in importResult.errors" :key="e.row">
              <td>第 {{ e.row }} 行</td><td>{{ e.reason }}</td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="modal-footer">
        <button @click="importing = null">关闭</button>
        <button class="primary" :disabled="!file" @click="doImport">开始导入</button>
      </div>
    </ModalPanel>
  </div>
</template>

<script setup>
import ModalPanel from '@/components/ModalPanel.vue'
import { useRoute } from 'vue-router'
import { ref, reactive, computed, onMounted, nextTick } from 'vue'
import api, { download } from '@/api'
import { auth, QUESTION_TYPE_LABEL, DIFFICULTY_LABEL } from '@/stores/auth'
import PageBar from '@/components/PageBar.vue'
import Icon from '@/components/Icon.vue'
import EmptyState from '@/components/EmptyState.vue'

const page = ref({ records: [], total: 0 })
const pageNo = ref(1)
const query = useRoute().query
const pageSize = ref(5)
const selected = ref([])
const loading = ref(true)
const preview = ref(false)
const searching = ref(!!query.keyword)
const searchInput = ref(null)
const filters = reactive({ type: '', difficulty: '', status: query.status || '', keyword: query.keyword || '', kpId: '' })
const kps = ref([])
const editing = ref(null)
const importing = ref(false)
const importResult = ref(null)
const file = ref(null)
const error = ref('')
const msg = ref('')

const totalPages = computed(() => Math.max(1, Math.ceil((page.value.total || 0) / pageSize.value)))
const needOptions = computed(() => editing.value && ['SINGLE', 'MULTI'].includes(editing.value.type))

function statusTag(s) {
  return { DRAFT: '', PENDING_REVIEW: 'warn', PUBLISHED: 'success', DISABLED: 'danger' }[s] || ''
}

function changePage(n, size = pageSize.value) {
  pageNo.value = n
  pageSize.value = size
  load()
}
function reset() { changePage(1) }
function toggleSearch() {
  searching.value = !searching.value
  if (searching.value) nextTick(() => searchInput.value?.focus())
  else { filters.keyword = ''; reset() }
}

let request = 0
async function load() {
  const id = ++request
  selected.value = []
  loading.value = true
  error.value = ''
  try {
    const result = await api.get('/questions', { ...filters, pageNo: pageNo.value, pageSize: pageSize.value })
    if (id !== request) return
    page.value = result
    if (pageNo.value > totalPages.value) changePage(totalPages.value)
  } catch (e) { if (id === request) error.value = e.message }
  finally { if (id === request) loading.value = false }
}

async function loadKps() {
  try { kps.value = (await api.get('/knowledge-points')).filter((k) => k.level === 3) } catch (e) { /* 忽略 */ }
}

function blank() {
  return {
    id: null, type: 'SINGLE', stem: '', options: [{ key: 'A', content: '' }, { key: 'B', content: '' }],
    answerText: '', analysis: '', pointsText: '', difficulty: 3, cognitiveLevel: '', source: '',
    discrimination: '', kpIds: [], primaryKpId: null
  }
}

function openCreate() {
  error.value = ''
  editing.value = blank()
  if (kps.value.length) {
    editing.value.primaryKpId = kps.value[0].id
    editing.value.kpIds = [kps.value[0].id]
  }
}

function canEdit(q) {
  return q.status === 'DRAFT' && (q.creatorId === auth.user.id || auth.has('RESEARCH_LEADER'))
}
function openEdit(q, readonly = false) {
  error.value = ''
  const opts = (q.options || []).map((o) => ({ ...o }))
  const ans = q.answer
  editing.value = {
    sourceRow: q, readonly: readonly || !canEdit(q), id: q.id, type: q.type, stem: q.stem, options: opts,
    answerText: Array.isArray(ans) ? ans.join(',') : (ans ?? ''),
    analysis: q.analysis || '',
    pointsText: (q.scoringPoints || []).map((p) => `${p.point}:${p.score}`).join('|'),
    difficulty: q.difficulty, cognitiveLevel: q.cognitiveLevel || '', source: q.source || '',
    discrimination: q.discrimination ?? '',
    kpIds: (q.knowledgePoints || []).map((k) => k.kpId),
    primaryKpId: (q.knowledgePoints || []).find((k) => k.isPrimary)?.kpId || null
  }
}

function addOption() {
  const next = [...'ABCDEFGHIJKLMNOPQRSTUVWXYZ'].find(key => !editing.value.options.some(o => o.key === key))
  if (!next) return
  editing.value.options.push({ key: next, content: '' })
}

function buildAnswer() {
  const t = editing.value.type
  const raw = editing.value.answerText
  if (t === 'MULTI' || t === 'BLANK') {
    return raw.split(/[,，]/).map((s) => s.trim()).filter(Boolean)
  }
  return raw.trim()
}

async function save() {
  error.value = ''
  try {
    const e = editing.value
    if (!e.stem.trim() || !e.primaryKpId || !e.answerText.trim()) throw new Error('请填写题干、标准答案并选择主知识点')
    const body = {
      type: e.type, stem: e.stem,
      options: needOptions.value ? e.options : null,
      answer: buildAnswer(),
      analysis: e.analysis || null,
      difficulty: e.difficulty,
      cognitiveLevel: e.cognitiveLevel || null,
      source: e.source || null,
      discrimination: e.discrimination === '' ? null : Number(e.discrimination),
      kpIds: [...new Set([...e.kpIds, e.primaryKpId])], primaryKpId: e.primaryKpId
    }
    if (e.type === 'SHORT') {
      body.scoringPoints = e.pointsText.split('|').filter(Boolean).map((seg) => {
        const i = seg.lastIndexOf(':')
        return { point: seg.slice(0, i).trim(), score: Number(seg.slice(i + 1).trim()) }
      })
    }
    if (e.id) await api.put(`/questions/${e.id}`, body)
    else await api.post('/questions', body)
    msg.value = e.id ? '题目已修改' : '题目已创建（草稿态）'
    editing.value = null
    if (e.id) load()
    else {
      Object.assign(filters, { type: '', difficulty: '', status: 'DRAFT', keyword: '', kpId: '' })
      reset()
    }
  } catch (err) { error.value = err.message }
}

async function submitReview(q) {
  const directPublish = auth.user.noReviewPublish
  if (!window.confirm(directPublish ? '确认免审发布此题？' : '确认将此题提交给教研组长审核？')) return
  try {
    const r = await api.post(`/questions/${q.id}/submit-review`, { directPublish })
    editing.value = null
    msg.value = r.status === 'PUBLISHED' ? '已免审直接发布' : '已提交审核，等待教研组长审阅'
    load()
  } catch (e) { error.value = e.message }
}

async function disable(q) {
  if (!window.confirm('停用后该题目不再进入组卷池。已被试卷引用的题目不允许物理删除，只能停用。确认停用？')) return
  try {
    await api.post(`/questions/${q.id}/disable`, { reason: '教师手动停用' })
    editing.value = null
    msg.value = '已停用'
    load()
  } catch (e) { error.value = e.message }
}

function openImport() {
  error.value = ''
  importing.value = true
  importResult.value = null
  file.value = null
}
function onFile(ev) { file.value = ev.target.files[0] }

async function doImport() {
  error.value = ''
  try {
    const fd = new FormData()
    fd.append('file', file.value)
    importResult.value = await api.post('/questions/import', fd)
    load()
  } catch (e) { error.value = e.message }
}

function downloadTemplate() { download('/questions/import/template', '题目导入模板.xlsx') }

onMounted(() => { loadKps(); load() })
</script>

<style scoped>
.filters { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 8px; margin-bottom: 24px; border-bottom: 1px solid var(--border); }
.tabs { gap: 4px; margin: 0; border: 0; }
.tab { padding: 13px 12px 15px; white-space: nowrap; }
.tab .tag { padding: 0 6px; font-weight: 400; }
.form-error { margin-right: auto; color: var(--danger); align-self: center; }
.answer-box { padding: 16px; background: var(--panel-soft); border-radius: var(--radius); }
.answer-box b { display: block; margin-top: 10px; }
.answer-box b:first-child { margin-top: 0; }
.filters select { width: auto; max-width: 155px; padding: 5px 10px; }
.bank { padding: 0; overflow: hidden; }
table { table-layout: fixed; min-width: 820px; }
th { height: 54px; font-weight: 600; font-size: 14px; color: inherit; }
td { height: 68px; }
th:nth-child(3), th:nth-child(5), th:nth-child(6) { width: 9.3%; }
th:nth-child(4) { width: 18%; }
th:last-child { width: 158px; padding-right: 24px; }
td:last-child { padding-right: 16px; }
.check { width: 49px; min-width: 0; padding: 0 0 0 24px; }
.check input { margin: 0; vertical-align: middle; }
.excerpt { display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; overflow-wrap: anywhere; line-height: 1.5; }
td .tag { border: 0; border-radius: 5px; padding: 2px 8px; }
td .link-action { font-size: 14px; padding-inline: 6px; }
.BLANK { background: #eee9f7; color: #594377; }
.SHORT { background: #faead7; color: #794720; }
.JUDGE { background: #e7efea; color: #345843; }
.dot { display: inline-block; width: 9px; height: 9px; margin-right: 6px; background: #51997f; border-radius: 50%; }
.medium { background: #e6a94d; }
.hard { background: #b74a51; }
.picked { background: var(--primary-soft); }
@media(max-width:1200px) {
  .filters { padding-bottom: 10px; margin-bottom: 16px; }
  .tabs { width: 100%; }
}
@media(max-width:700px) {
  .filters .row { display: grid; width: 100%; grid-template-columns: auto repeat(3,minmax(0,1fr)); gap: 4px; }
  .filters select { font-size: 12px; padding: 4px 2px; }
  .tabs { display: grid; grid-template-columns: repeat(3,1fr); gap: 0; }
  .tab { padding: 9px 0; }
  .bank table, .bank tbody { display: block; min-width: 0; }
  tbody tr { display: grid; grid-template-columns: 24px auto auto 1fr; align-items: center; padding: 12px; gap: 8px; }
  thead { display: block; padding: 12px; background: var(--panel-soft); }
  thead tr { display: flex; gap: 8px; align-items: center; }
  .bank thead th:nth-child(n+3) { display: none; }
  tbody tr { border-top: 1px solid var(--border); }
  .bank th, .bank td { display: block; height: auto; padding: 0; border: 0; min-width: 0; width: auto; }
  td:nth-child(2) { grid-column: 2 / -1; font-weight: 600; }
  td:nth-child(3) { grid-column: 2; }
  td:nth-child(4) { grid-column: 2 / -1; grid-row: 2; color: var(--muted); font-size: 13px; }
  td:last-child { grid-column: 2 / -1; }
  .excerpt { -webkit-line-clamp: 3; }
  .bank td:last-child { margin-top: -6px; }
}
</style>
