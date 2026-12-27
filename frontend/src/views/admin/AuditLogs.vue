<template>
  <div>
    <div class="page-head">
      <div><h2 class="page-title">操作审计</h2><div class="muted">共 {{ page.total }} 条记录 · 按操作类型和执行结果筛选</div></div>
      <button @click="action = ''; result = ''; changePage(1)">重置筛选</button>
    </div>
    <div v-if="error" class="alert error">{{ error }}</div>

    <div class="row mb16">
        <input v-model="action" class="grow" aria-label="操作关键字" placeholder="操作关键字，如 SCORE_EXPORT" @keyup.enter="changePage(1)" />
        <select v-model="result" aria-label="执行结果" style="width:150px" @change="changePage(1)">
          <option value="">全部结果</option>
          <option value="SUCCESS">成功</option>
          <option value="DENIED">拒绝</option>
          <option value="FAILED">失败</option>
        </select>
        <button class="primary" @click="changePage(1)"><Icon name="search" :size="15" /> 查询</button>


    </div>
    <div class="card list-panel">
      <div v-if="page.records.length" class="scroll-table">
      <table class="compact">
        <thead><tr><th>ID</th><th>时间</th><th>动作</th><th>对象</th><th>操作人</th><th>结果</th><th>明细</th></tr></thead>
        <tbody>
          <tr v-for="a in page.records" :key="a.id">
            <td data-label="ID">{{ a.id }}</td>
            <td data-label="时间" class="small nowrap">{{ a.createdAt.replace('T',' ') }}</td>
            <td data-label="动作"><span class="tag">{{ a.action }}</span></td>
            <td data-label="对象" class="small">{{ a.targetType }}:{{ a.targetId }}</td>
            <td data-label="操作人" class="small">{{ a.actorId ?? '—' }} {{ ROLE_LABEL[a.actorRole] || a.actorRole || '' }}</td>
            <td data-label="结果">
              <span class="tag" :class="a.result === 'SUCCESS' ? 'success' : a.result === 'DENIED' ? 'danger' : 'warn'">
                {{ { SUCCESS: '成功', DENIED: '拒绝', FAILED: '失败' }[a.result] || a.result }}
              </span>
            </td>
            <td data-label="明细"><button class="link-action" @click="detail = a">查看</button></td>
          </tr>
        </tbody>
      </table>
      </div>
      <EmptyState v-else text="没有符合条件的记录" hint="请调整筛选条件" />
      <PageBar :total="page.total" :page="pageNo" :size="pageSize" @change="changePage" />
    </div>
    <ModalPanel v-if="detail" @close="detail = null">
      <h3 class="modal-title">操作明细 · {{ detail.action }}</h3>
      <div class="stem">{{ detail.detail || '暂无明细' }}</div>
      <div class="modal-footer"><button @click="detail = null">关闭</button></div>
    </ModalPanel>
  </div>
</template>

<script setup>
import ModalPanel from '@/components/ModalPanel.vue'
import { ref, onMounted } from 'vue'
import { ROLE_LABEL } from '@/stores/auth'
import api from '@/api'
import PageBar from '@/components/PageBar.vue'
import Icon from '@/components/Icon.vue'
import EmptyState from '@/components/EmptyState.vue'

const page = ref({ records: [], total: 0 })
const pageNo = ref(1)
const pageSize = ref(10)
function changePage(number, size = pageSize.value) {
  pageNo.value = number
  pageSize.value = size
  load()
}
const detail = ref(null)
const action = ref('')
const result = ref('')
const error = ref('')

let request = 0
async function load() {
  const id = ++request
  error.value = ''
  try {
    const resultPage = await api.get('/audit-logs', {
      pageNo: pageNo.value, pageSize: pageSize.value, action: action.value, result: result.value
    })
    if (id === request) page.value = resultPage
  } catch (e) { if (id === request) error.value = e.message }
}

onMounted(load)
</script>
