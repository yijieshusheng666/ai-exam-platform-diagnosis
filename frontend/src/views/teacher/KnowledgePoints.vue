<template>
  <div>
    <div class="page-head">
      <div><h2 class="page-title">知识点</h2><div class="muted">按学科、章节和知识点三级管理</div></div>
      <input type="search" v-model.trim="search" class="tree-filter" placeholder="搜索名称或编码" aria-label="搜索名称或编码" />
    </div>
    <div v-if="error" class="alert error">{{ error }}</div>
    <div v-if="msg" class="alert success">{{ msg }}</div>

    <div class="card">
      <div v-if="!filtered.length" class="muted">暂无匹配的知识点</div>
      <div class="tree">
        <div v-for="n in filtered" :key="n.id">
          <div class="node">
            <span class="tag">{{ levelName(n.level) }}</span>
            <strong>{{ n.name }}</strong>
            <span class="muted small">{{ n.code }}</span>
            <button v-if="writable" class="small ghost" @click="openCreate(n)">添加子节点</button>
            <button v-if="writable" class="small ghost" @click="openEdit(n)">修改</button>
          </div>
          <div v-for="c in n.children" :key="c.id" class="child">
            <div class="node">
              <span class="tag">{{ levelName(c.level) }}</span>
              <strong>{{ c.name }}</strong>
              <span class="muted small">{{ c.code }}</span>
              <button v-if="writable && c.level < 3" class="small ghost" @click="openCreate(c)">添加子节点</button>
              <button v-if="writable" class="small ghost" @click="openEdit(c)">修改</button>
            </div>
            <div v-for="g in c.children" :key="g.id" class="grandchild">
              <div class="node">
                <span class="tag primary">{{ levelName(g.level) }}</span>
                <span>{{ g.name }}</span>
                <span class="muted small">{{ g.code }}</span>
                <button v-if="writable" class="small ghost" @click="openEdit(g)">修改</button>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>

    <ModalPanel v-if="editing" @close="editing = null">
      <div v-if="error" class="alert error">{{ error }}</div>
      <div class="modal-title">{{ editing.id ? '修改知识点' : '新增知识点' }}</div>
      <div class="field"><label>编码（唯一）</label><input v-model="editing.code" /></div>
      <div class="field"><label>名称</label><input v-model="editing.name" /></div>
      <div class="field"><label>排序号</label><input v-model.number="editing.orderNo" type="number" /></div>
      <div class="muted small">
        层级为学科、章节、知识点三级；学科归属由父节点决定。
      </div>
      <div class="modal-footer">
        <button @click="editing = null">取消</button>
        <button class="primary" @click="save">保存</button>
      </div>
    </ModalPanel>
  </div>
</template>

<script setup>
import ModalPanel from '@/components/ModalPanel.vue'
import { ref, computed, onMounted } from 'vue'
import api from '@/api'
import { auth } from '@/stores/auth'

const tree = ref([])
const search = ref('')
const filtered = computed(() => {
  const key = search.value.toLowerCase()
  function select(nodes) {
    return nodes.flatMap(n => {
      if ((n.name + ' ' + n.code).toLowerCase().includes(key)) return [n]
      const children = select(n.children || [])
      return children.length ? [{ ...n, children }] : []
    })
  }
  return select(tree.value)
})
const editing = ref(null)
const error = ref('')
const msg = ref('')

const writable = computed(() => auth.has('RESEARCH_LEADER', 'SYS_ADMIN'))
function levelName(l) { return { 1: '学科', 2: '章节', 3: '知识点' }[l] || l }

async function load() {
  try { tree.value = await api.get('/knowledge-points/tree') } catch (e) { error.value = e.message }
}

function openCreate(parent) {
  editing.value = { id: null, code: '', name: '', orderNo: 0, parentId: parent.id, subjectId: parent.subjectId }
}
function openEdit(n) {
  editing.value = { id: n.id, code: n.code, name: n.name, orderNo: n.orderNo, parentId: n.parentId, subjectId: n.subjectId }
}

async function save() {
  error.value = ''
  try {
    const e = editing.value
    const body = { code: e.code, name: e.name, orderNo: e.orderNo, subjectId: e.subjectId, parentId: e.parentId }
    if (e.id) await api.put(`/knowledge-points/${e.id}`, body)
    else await api.post('/knowledge-points', body)
    msg.value = '保存成功'
    editing.value = null
    load()
  } catch (err) { error.value = err.message }
}

onMounted(load)
</script>

<style scoped>
.tree { font-size: 14px; }
.tree-filter { width: min(300px,100%); }
.node { display: flex; align-items: center; flex-wrap: wrap; gap: 10px; padding-block: 9px; border-bottom: 1px solid var(--border); }
.node:hover { background: var(--panel-soft); }
.node button:first-of-type { margin-left: auto; }
.node button { white-space: nowrap; }
.child { padding-left: 26px; }
.grandchild { padding-left: 26px; }
@media(max-width:700px) {
  .node { gap: 4px 8px; }
  .child, .grandchild { padding-left: 12px; }
  .node .muted { flex-basis: 100%; order: 2; }
}
</style>
