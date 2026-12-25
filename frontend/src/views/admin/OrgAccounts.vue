<template>
  <div>
    <h2 class="page-title">组织与账号</h2>
    <div v-if="error" class="alert error">{{ error }}</div>
    <div v-if="msg" class="alert success">{{ msg }}</div>

    <div class="card">
      <div class="card-title">组织结构</div>
      <div v-for="s in org.schools" :key="s.id">
        <div><strong>{{ s.name }}</strong></div>
        <div v-for="g in s.grades" :key="g.id" style="padding-left:24px">
          <div class="muted">{{ g.name }}</div>
          <div style="padding-left:24px">
            <span v-for="c in g.classes" :key="c.id" class="tag" style="margin-right:6px">{{ c.name }}</span>
          </div>
        </div>
      </div>
      <div class="row mt16">
        <span class="muted">学科：</span>
        <span v-for="x in org.subjects" :key="x.id" class="tag">{{ x.name }}（{{ x.code }}）</span>
      </div>
    </div>

    <div class="card">
      <div class="card-title">账号</div>
      <div class="row mb8">
        <select v-model="role" style="width:170px" @change="load">
          <option value="">全部角色</option>
          <option v-for="(v, k) in ROLE_LABEL" :key="k" :value="k">{{ v }}</option>
        </select>
        <input v-model="keyword" class="grow" placeholder="用户名或姓名" @keyup.enter="load" />
        <button class="link-action" @click="load"><Icon name="search" :size="15" /> 查询</button>
        <button v-if="writable" class="primary" @click="openCreate"><Icon name="plus" :size="15" /> 新增账号</button>
      </div>
      <table>
        <thead><tr><th>ID</th><th>用户名</th><th>姓名</th><th>角色</th><th>班级</th><th>学科</th><th>状态</th><th>免审发布</th><th class="right">操作</th></tr></thead>
        <tbody>
          <tr v-for="u in page.records" :key="u.id">
            <td>{{ u.id }}</td>
            <td>{{ u.username }}</td>
            <td>{{ u.realName }}</td>
            <td><span class="tag">{{ ROLE_LABEL[u.role] || u.role }}</span></td>
            <td>{{ u.classId || '—' }}</td>
            <td>{{ u.subjectId || '—' }}</td>
            <td><span class="tag" :class="u.status === 'ACTIVE' ? 'success' : 'danger'">{{ u.status }}</span></td>
            <td><span class="tag" :class="u.noReviewPublish ? 'success' : ''">{{ u.noReviewPublish ? '是' : '否' }}</span></td>
            <td class="right nowrap">
              <button v-if="writable" class="small" @click="openEdit(u)">修改</button>
              <button v-if="writable" class="small" @click="resetPwd(u)">重置密码</button>
            </td>
          </tr>
        </tbody>
      </table>
      <div class="pager">
        <span class="muted small">共 {{ page.total }} 个账号</span>
        <button class="small" :disabled="pageNo <= 1" @click="pageNo--; load()">上一页</button>
        <span class="small">{{ pageNo }}</span>
        <button class="small" :disabled="pageNo * pageSize >= page.total" @click="pageNo++; load()">下一页</button>
      </div>
    </div>

    <div v-if="editing" class="modal-backdrop" @click.self="editing = null">
      <div class="modal">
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
          <div class="field">
            <label>班级（学生）</label>
            <select v-model="editing.classId">
              <option :value="null">无</option>
              <option v-for="c in classes" :key="c.id" :value="c.id">{{ c.name }}</option>
            </select>
          </div>
        </div>
        <div class="field">
          <label>任教学科（教师 / 教研组长）</label>
          <select v-model="editing.subjectId">
            <option :value="null">无</option>
            <option v-for="s in org.subjects" :key="s.id" :value="s.id">{{ s.name }}</option>
          </select>
        </div>
        <div class="row">
          <label class="row gap8" style="width:auto">
            <input type="checkbox" style="width:auto" v-model="editing.noReviewPublish" /> 免审直接发布（由教研组长按人授予）
          </label>
        </div>
        <div class="modal-footer">
          <button @click="editing = null">取消</button>
          <button class="primary" @click="save">保存</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import api from '@/api'
import { auth, ROLE_LABEL } from '@/stores/auth'
import Icon from '@/components/Icon.vue'
import EmptyState from '@/components/EmptyState.vue'

const org = ref({ schools: [], subjects: [] })
const classes = ref([])
const page = ref({ records: [], total: 0 })
const pageNo = ref(1)
const pageSize = 20
const role = ref('')
const keyword = ref('')
const editing = ref(null)
const error = ref('')
const msg = ref('')

const writable = computed(() => auth.has('SYS_ADMIN'))

async function load() {
  try {
    page.value = await api.get('/users', { pageNo: pageNo.value, pageSize, role: role.value, keyword: keyword.value })
  } catch (e) { error.value = e.message }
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
        realName: e.realName, role: e.role, classId: e.classId,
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
  const pwd = window.prompt(`为 ${u.username} 设置新密码（至少 6 位）`, '123456')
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
