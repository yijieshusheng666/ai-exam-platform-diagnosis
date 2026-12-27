<template>
  <div>
    <div class="page-head">
      <div><h2 class="page-title">组织账号</h2><div class="muted">共 {{ page.total }} 个账号 · {{ writable ? '管理班级、角色和任课关系' : '查看授权范围内的班级与账号' }}</div></div>
      <button v-if="writable" class="primary" @click="openCreate"><Icon name="plus" :size="16" /> 新增账号</button>
    </div>
    <div v-if="error" class="alert error">{{ error }}</div>
    <div v-if="msg" class="alert success">{{ msg }}</div>

    <details class="card">
      <summary>组织结构 · {{ classes.length }} 个班级</summary>
      <div v-for="s in org.schools" :key="s.id">
        <div><strong>{{ s.name }}</strong></div>
        <div v-for="g in s.grades" :key="g.id" style="padding-left:24px">
          <div class="muted">{{ g.name }} <button v-if="writable" class="small ghost" @click="addClass(g)">新增班级</button></div>
          <div style="padding-left:24px">
            <span v-for="c in g.classes" :key="c.id" class="tag" style="margin-right:6px">{{ c.name }}</span>
          </div>
        </div>
      </div>
      <div class="row mt16">
        <span class="muted">学科：</span>
        <span v-for="x in org.subjects" :key="x.id" class="tag">{{ x.name }}（{{ x.code }}）</span>
      </div>
    </details>

    <div class="row mb16">
        <select v-if="!auth.has('TEACHER')" v-model="role" aria-label="角色" style="width:170px" @change="pageNo = 1; load()">
          <option value="">全部角色</option>
          <option v-for="(v, k) in ROLE_LABEL" :key="k" :value="k">{{ v }}</option>
        </select>
        <input v-model="keyword" aria-label="用户名或姓名" class="grow" placeholder="用户名或姓名" @keyup.enter="changePage(1)" />
        <button class="primary" @click="changePage(1)"><Icon name="search" :size="15" /> 查询</button>
    </div>
    <div class="card list-panel">
      <div v-if="page.records.length" class="scroll-table">
      <table class="compact">
        <thead><tr><th>ID</th><th>用户名</th><th>姓名</th><th>角色</th><th>班级</th><th>学科</th><th>状态</th><th>免审发布</th><th v-if="writable" class="right">操作</th></tr></thead>
        <tbody>
          <tr v-for="u in page.records" :key="u.id">
            <td data-label="ID">{{ u.id }}</td>
            <td data-label="用户名">{{ u.username }}</td>
            <td data-label="姓名">{{ u.realName }}</td>
            <td data-label="角色"><span class="tag">{{ ROLE_LABEL[u.role] || u.role }}</span></td>
            <td data-label="班级">{{ classes.find(c => c.id === u.classId)?.name || '—' }}</td>
            <td data-label="学科">{{ org.subjects.find(s => s.id === u.subjectId)?.name || '—' }}</td>
            <td data-label="状态"><span class="tag" :class="u.status === 'ACTIVE' ? 'success' : 'danger'">{{ { ACTIVE: '正常', LOCKED: '已锁定', DISABLED: '已停用' }[u.status] }}</span></td>
            <td data-label="免审发布"><span class="tag" :class="u.noReviewPublish ? 'success' : ''">{{ u.noReviewPublish ? '是' : '否' }}</span></td>
            <td data-label="操作" v-if="writable" class="right nowrap">
              <button v-if="writable && u.role === 'TEACHER'" class="link-action" @click="teaching(u)">任课班级</button>
              <button class="link-action" @click="openEdit(u)">修改</button>
              <button class="link-action" @click="resetPwd(u)">重置密码</button>
            </td>
          </tr>
        </tbody>
      </table>
      </div>
      <EmptyState v-else text="没有符合条件的记录" hint="请调整筛选条件" />
      <PageBar :total="page.total" :page="pageNo" :size="pageSize" @change="changePage" />
    </div>

    <ModalPanel v-if="teacher" @close="teacher = null">
      <h3 class="modal-title">{{ teacher.realName }}的任课班级</h3>
      <div v-if="error" class="alert error">{{ error }}</div>
      <div v-for="a in assignments" :key="a.id" class="row mb8">
        {{ classes.find(c => c.id === a.classId)?.name }} · {{ org.subjects.find(s => s.id === a.subjectId)?.name }}
        <button class="small" @click="removeTeaching(a)">解除任课</button>
      </div>
      <p class="muted small">班主任仍可查看自己管理的班级。</p>
      <div class="row">
        <select v-model="cid" class="grow" aria-label="任课班级"><option v-for="c in classes" :key="c.id" :value="c.id">{{ c.name }}</option></select>
        <select v-model="sid" class="grow" aria-label="任教学科"><option v-for="s in org.subjects" :key="s.id" :value="s.id">{{ s.name }}</option></select>
        <button class="primary" :disabled="!sid || !cid" @click="addTeaching">添加任课</button>
      </div>
      <div class="modal-footer"><button @click="teacher = null">关闭</button></div>
    </ModalPanel>

    <ModalPanel v-if="editing" @close="editing = null">
      <div v-if="error" class="alert error">{{ error }}</div>
      <div v-if="editing.id" class="field">
        <label>账号状态</label>
        <select v-model="editing.status"><option value="ACTIVE">正常</option><option value="DISABLED">停用</option><option v-if="editing.status === 'LOCKED'" value="LOCKED">已锁定</option></select>
      </div>
      <div class="modal-title">{{ editing.id ? '修改账号' : '新增账号' }}</div>
      <div class="grid-2">
        <div class="field"><label>用户名</label><input v-model="editing.username" :disabled="!!editing.id" /></div>
        <div class="field"><label>姓名</label><input v-model="editing.realName" /></div>
      </div>
      <div v-if="!editing.id" class="field"><label>初始密码（至少 6 位）</label><input v-model="editing.password" type="password" /></div>
      <div class="grid-2">
        <div class="field">
          <label>角色</label>
          <select v-model="editing.role">
            <option v-for="(v, k) in ROLE_LABEL" :key="k" :value="k">{{ v }}</option>
          </select>
        </div>
        <div class="field" v-if="editing.role === 'STUDENT'">
          <label>班级（学生）</label>
          <select v-model="editing.classId">
            <option :value="null">无</option>
            <option v-for="c in classes" :key="c.id" :value="c.id">{{ c.name }}</option>
          </select>
        </div>
      </div>
      <div v-if="['TEACHER','RESEARCH_LEADER'].includes(editing.role)" class="field">
        <label>任教学科（教师 / 教研组长）</label>
        <select v-model="editing.subjectId">
          <option :value="null">无</option>
          <option v-for="s in org.subjects" :key="s.id" :value="s.id">{{ s.name }}</option>
        </select>
      </div>
      <div class="row">
        <label v-if="['TEACHER','RESEARCH_LEADER'].includes(editing.role)" class="row gap8" style="width:auto">
          <input type="checkbox" style="width:auto" v-model="editing.noReviewPublish" /> 免审直接发布
        </label>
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
import { auth, ROLE_LABEL } from '@/stores/auth'
import PageBar from '@/components/PageBar.vue'
import Icon from '@/components/Icon.vue'
import EmptyState from '@/components/EmptyState.vue'

const org = ref({ schools: [], subjects: [] })
const classes = ref([])
const page = ref({ records: [], total: 0 })
const pageNo = ref(1)
const pageSize = ref(10)
function changePage(number, size = pageSize.value) {
  pageNo.value = number
  pageSize.value = size
  load()
}
const role = ref('')
const keyword = ref('')
const editing = ref(null)
const teacher = ref(null)
const assignments = ref([])
const cid = ref(null)
const sid = ref(null)

async function addClass(grade) {
  const name = window.prompt('请输入班级名称')?.trim()
  if (!name) return
  try {
    const row = await api.post('/organizations/classes', { name, gradeId: grade.id })
    grade.classes.push(row)
    classes.value.push(row)
  } catch (e) { error.value = e.message }
}
async function teaching(user) {
  error.value = ''
  try {
    assignments.value = await api.get('/teaching-assignments', { teacherId: user.id })
    teacher.value = user
    cid.value = classes.value[0]?.id
    sid.value = user.subjectId || org.value.subjects[0]?.id
  } catch (e) { error.value = e.message }
}
async function addTeaching() {
  try {
    await api.post('/users/' + teacher.value.id + '/teaching?classId=' + cid.value + '&subjectId=' + sid.value)
    await teaching(teacher.value)
  } catch (e) { error.value = e.message }
}
async function removeTeaching(a) {
  if (!window.confirm('确认解除该任课关系？教师的数据访问范围会随之更新。')) return
  try {
    await api.del('/teaching-assignments/' + a.id)
    await teaching(teacher.value)
  } catch (e) { error.value = e.message }
}
const error = ref('')
const msg = ref('')

const writable = computed(() => auth.has('SYS_ADMIN'))

let request = 0
async function load() {
  const id = ++request
  error.value = ''
  try {
    const resultPage = await api.get('/users', { pageNo: pageNo.value, pageSize: pageSize.value, role: role.value, keyword: keyword.value })
    if (id === request) page.value = resultPage
  } catch (e) { if (id === request) error.value = e.message }
}

function openCreate() {
  editing.value = { id: null, username: '', realName: '', password: '', role: 'STUDENT', classId: null, subjectId: null, noReviewPublish: false }
}
function openEdit(u) {
  editing.value = { ...u, password: '' }
}

async function save() {
  error.value = ''
  try {
    const e = editing.value
    if (e.id) {
      await api.put(`/users/${e.id}`, {
        status: e.status, realName: e.realName, role: e.role, classId: e.classId,
        subjectId: e.subjectId, noReviewPublish: e.noReviewPublish
      })
      msg.value = '账号已修改'
    } else {
      await api.post('/users', {
        user: {
          username: e.username, realName: e.realName, role: e.role,
          classId: e.classId, subjectId: e.subjectId, noReviewPublish: e.noReviewPublish
        },
        password: e.password
      })
      msg.value = '账号已创建'
    }
    editing.value = null
    load()
  } catch (err) { error.value = err.message }
}

async function resetPwd(u) {
  const pwd = window.prompt(`为 ${u.username} 设置新密码（至少 6 位）`)
  if (!pwd) return
  try {
    await api.post(`/users/${u.id}/reset-password`, { password: pwd })
    msg.value = '密码已重置'
  } catch (e) { error.value = e.message }
}

onMounted(async () => {
  try {
    org.value = await api.get('/organizations/tree')
    classes.value = await api.get('/organizations/classes')
  } catch (e) { /* 忽略 */ }
  load()
})
</script>
