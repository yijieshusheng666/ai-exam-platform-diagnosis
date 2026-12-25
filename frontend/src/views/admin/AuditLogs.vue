<template>
  <div>
    <h2 class="page-title">操作审计</h2>
    <div v-if="error" class="alert error">{{ error }}</div>

    <div class="card">
      <div class="row mb8">
        <input v-model="action" class="grow" style="max-width:240px" placeholder="动作关键字（如 SCORE_EXPORT）" @keyup.enter="load" />
        <select v-model="result" style="width:150px" @change="load">
          <option value="">全部结果</option>
          <option value="SUCCESS">SUCCESS</option>
          <option value="DENIED">DENIED</option>
          <option value="FAILED">FAILED</option>
        </select>
        <button class="link-action" @click="load"><Icon name="search" :size="15" /> 查询</button>
        <span class="tag">共 {{ page.total }} 条</span>
      </div>

      <table>
        <thead><tr><th>ID</th><th>时间</th><th>动作</th><th>对象</th><th>操作人</th><th>结果</th><th>明细</th></tr></thead>
        <tbody>
          <tr v-for="a in page.records" :key="a.id">
            <td>{{ a.id }}</td>
            <td class="small nowrap">{{ a.createdAt }}</td>
            <td><span class="tag">{{ a.action }}</span></td>
            <td class="small">{{ a.targetType }}:{{ a.targetId }}</td>
            <td class="small">{{ a.actorId ?? '—' }} {{ a.actorRole || '' }}</td>
            <td>
              <span class="tag" :class="a.result === 'SUCCESS' ? 'success' : a.result === 'DENIED' ? 'danger' : 'warn'">
                {{ a.result }}
              </span>
            </td>
            <td class="small" style="max-width:340px"><div class="stem">{{ a.detail }}</div></td>
          </tr>
        </tbody>
      </table>
      <div class="pager">
        <button class="small" :disabled="pageNo <= 1" @click="pageNo--; load()">上一页</button>
        <span class="small">{{ pageNo }}</span>
        <button class="small" :disabled="pageNo * pageSize >= page.total" @click="pageNo++; load()">下一页</button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import api from '@/api'
import Icon from '@/components/Icon.vue'
import EmptyState from '@/components/EmptyState.vue'

const page = ref({ records: [], total: 0 })
const pageNo = ref(1)
const pageSize = 20
const action = ref('')
const result = ref('')
const error = ref('')

async function load() {
  try {
    page.value = await api.get('/audit-logs', {
      pageNo: pageNo.value, pageSize, action: action.value, result: result.value
    })
  } catch (e) { error.value = e.message }
}

onMounted(load)
</script>
