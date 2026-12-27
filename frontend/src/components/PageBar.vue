<template>
  <div class="pages row">
    <span class="muted">第 {{ total ? (page - 1) * size + 1 : 0 }}–{{ Math.min(page * size,total) }} 条 / 共 {{ total.toLocaleString() }} 条</span>
    <select :value="size" aria-label="每页条数" @change="emit('change', 1, Number($event.target.value))">
      <option v-for="n in [5,10,20,50]" :key="n" :value="n">{{ n }} 条/页</option>
    </select>
    <div class="numbers">
      <button aria-label="上一页" :disabled="page <= 1" @click="emit('change', page - 1, size)">‹</button>
      <template v-for="(n,i) in numbers" :key="n">
        <span v-if="i && numbers[i-1] + 1 < n">…</span>
        <button :aria-current="n === page ? 'page' : null" @click="emit('change', n, size)">{{ n }}</button>
      </template>
      <button aria-label="下一页" :disabled="page >= last" @click="emit('change', page + 1, size)">›</button>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({ total: Number, page: Number, size: Number })
const emit = defineEmits(['change'])
const last = computed(() => Math.max(1, Math.ceil(props.total / props.size)))
const numbers = computed(() => {
  const end = last.value
  const start = Math.max(2, Math.min(props.page - 1, end - 3))
  return [...new Set([1, start, start + 1, start + 2, end].filter(n => n <= end))]
})
</script>

<style scoped>
.pages { border-top: 1px solid var(--border); padding: 14px 24px; min-height: 65px; }
select { width: auto; padding: 5px 10px; }
.numbers { margin-left: auto; display: flex; align-items: center; gap: 4px; }
.numbers button { border: 0; min-width: 30px; padding: 4px 7px; border-radius: 5px; }
.numbers button[aria-current] { background: var(--primary-soft); color: var(--primary); }
@media(max-width:700px) {
  .pages { padding: 12px; justify-content: space-between; }
  .numbers { margin: auto; gap: 2px; }
}
</style>
