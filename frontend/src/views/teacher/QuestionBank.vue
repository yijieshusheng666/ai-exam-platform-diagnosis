<template>
  <div>
    <h2 class="page-title">题库维护</h2>
    <div v-if="error" class="alert error">{{ error }}</div>
    <div v-if="msg" class="alert success">{{ msg }}</div>

    <div class="card">
      <div class="row mb8">
        <select v-model="filters.type" style="width:130px" @change="load">
          <option value="">全部题型</option>
          <option v-for="(v, k) in QUESTION_TYPE_LABEL" :key="k" :value="k">{{ v }}</option>
        </select>
        <select v-model="filters.difficulty" style="width:120px" @change="load">
          <option value="">全部难度</option>
          <option v-for="(v, k) in DIFFICULTY_LABEL" :key="k" :value="k">{{ v }}</option>
        </select>
        <select v-model="filters.status" style="width:130px" @change="load">
          <option value="">全部状态</option>
          <option value="DRAFT">草稿</option>
          <option value="PENDING_REVIEW">待审</option>
          <option value="PUBLISHED">已发布</option>
          <option value="DISABLED">已停用</option>
        </select>
        <input v-model="filters.keyword" class="grow" placeholder="题干关键字" @keyup.enter="load" />
        <button class="link-action" @click="load"><Icon name="search" :size="15" /> 查询</button>
        <button class="primary" @click="openCreate"><Icon name="plus" :size="15" /> 录入题目</button>
        <button class="link-action" @click="openImport"><Icon name="upload" :size="15" /> 批量导入</button>
        <button class="link-action" @click="downloadTemplate"><Icon name="download" :size="15" /> 下载模板</button>
      </div>

      <EmptyState v-if="!page.records.length" icon="bank" text="没有符合条件的题目"
        hint="可调整筛选条件，或点击「录入题目」新增" />
      <table v-else>
        <thead>
          <tr><th>ID</th><th>题型</th><th>题干</th><th>难度</th><th>知识点</th><th>状态</th><th>创建人</th><th class="right">操作</th></tr>
        </thead>
        <tbody>
          <tr v-for="q in page.records" :key="q.id">
            <td>{{ q.id }}</td>
            <td><span class="tag">{{ q.typeLabel }}</span></td>
            <td style="max-width:340px"><div class="stem small">{{ q.stem }}</div></td>
            <td><span class="tag">{{ q.difficultyLabel }}</span></td>
            <td class="small">
              <div v-for="k in q.knowledgePoints" :key="k.kpId">
                {{ k.name }}<span v-if="k.isPrimary" class="tag primary">主</span>
              </div>
            </td>
            <td>
              <span class="tag" :class="statusTag(q.status)">{{ q.statusLabel }}</span>
              <div v-if="q.reviewComment" class="alert warn small mt8">退回意见：{{ q.reviewComment }}</div>
            </td>
            <td class="small">{{ q.creatorName }}</td>
            <td class="right nowrap">
              <button class="small" @click="openEdit(q)">{{ canEdit(q) ? '修改' : '查看' }}</button>
              <button v-if="q.status === 'DRAFT' && q.creatorId === auth.user.id" class="small primary" @click="submitReview(q)">提交审核</button>
              <button v-if="q.status === 'PUBLISHED' && (auth.has('RESEARCH_LEADER') || q.creatorId === auth.user.id)" class="small" @click="disable(q)">停用</button>
            </td>
          </tr>
        </tbody>
      </table>
      <div class="pager">
        <span class="muted small">共 {{ page.total }} 题</span>
        <button class="small" :disabled="pageNo <= 1" @click="pageNo--; load()">上一页</button>
        <span class="small">{{ pageNo }} / {{ totalPages }}</span>
        <button class="small" :disabled="pageNo >= totalPages" @click="pageNo++; load()">下一页</button>
      </div>
    </div>

    <!-- 录入 / 修改 -->
    <div v-if="editing" class="modal-backdrop" @click.self="editing = null">
      <div class="modal">
        <div v-if="error" class="alert error">{{ error }}</div>
        <fieldset :disabled="editing.readonly" style="border:0;padding:0;margin:0;min-width:0">
        <div class="modal-title">{{ editing.id ? `题目 #${editing.id}` : '录入题目' }}</div>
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

        </fieldset>
        <div class="modal-footer">
          <button @click="editing = null">关闭</button>
          <button v-if="!editing.readonly" class="primary" @click="save">保存</button>
        </div>
      </div>
    </div>

    <!-- 批量导入 -->
    <div v-if="importing" class="modal-backdrop" @click.self="importing = null">
      <div class="modal">
        <div class="modal-title">批量导入题目</div>
        <div class="alert info">
          按模板导入，导入前逐行校验；错误数据不入库并逐行提示原因。文件大小上限 10MB。
        </div>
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
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import api, { download } from '@/api'
import { auth, QUESTION_TYPE_LABEL, DIFFICULTY_LABEL } from '@/stores/auth'
import Icon from '@/components/Icon.vue'
import EmptyState from '@/components/EmptyState.vue'

const page = ref({ records: [], total: 0 })
const pageNo = ref(1)
const pageSize = 20
const filters = reactive({ type: '', difficulty: '', status: '', keyword: '' })
const kps = ref([])
const editing = ref(null)
const importing = ref(false)
const importResult = ref(null)
const file = ref(null)
const error = ref('')
const msg = ref('')

const totalPages = computed(() => Math.max(1, Math.ceil((page.value.total || 0) / pageSize)))
const needOptions = computed(() => editing.value && ['SINGLE', 'MULTI'].includes(editing.value.type))

function statusTag(s) {
  return { DRAFT: '', PENDING_REVIEW: 'warn', PUBLISHED: 'success', DISABLED: 'danger' }[s] || ''
}

async function load() {
  error.value = ''
  try {
    page.value = await api.get('/questions', {
      pageNo: pageNo.value, pageSize,
      type: filters.type, difficulty: filters.difficulty,
      status: filters.status, keyword: filters.keyword
    })
  } catch (e) { error.value = e.message }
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
function openEdit(q) {
  error.value = ''
  const opts = (q.options || []).map((o) => ({ ...o }))
  const ans = q.answer
  editing.value = {
    readonly: !canEdit(q), id: q.id, type: q.type, stem: q.stem, options: opts,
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
  const next = String.fromCharCode(65 + editing.value.options.length)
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
    load()
  } catch (err) { error.value = err.message }
}

async function submitReview(q) {
  try {
    const r = await api.post(`/questions/${q.id}/submit-review`, { directPublish: true })
    msg.value = r.status === 'PUBLISHED' ? '已免审直接发布' : '已提交审核，等待教研组长审阅'
    load()
  } catch (e) { error.value = e.message }
}

async function disable(q) {
  if (!window.confirm('停用后该题目不再进入组卷池。已被试卷引用的题目不允许物理删除，只能停用。确认停用？')) return
  try {
    await api.post(`/questions/${q.id}/disable`, { reason: '教师手动停用' })
    msg.value = '已停用'
    load()
  } catch (e) { error.value = e.message }
}

function openImport() { importing.value = true; importResult.value = null; file.value = null }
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
