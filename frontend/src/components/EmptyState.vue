<template>
  <div class="empty-state">
    <div class="badge">
      <Icon :name="icon" :size="32" :stroke="1.3" />
    </div>
    <div class="text">{{ text }}</div>
    <div v-if="hint" class="hint">{{ hint }}</div>
    <slot />
  </div>
</template>

<script setup>
import Icon from './Icon.vue'

defineProps({
  icon: { type: String, default: 'empty' },
  text: { type: String, default: '暂无数据' },
  hint: { type: String, default: '' }
})
</script>

<style scoped>
.empty-state {
  display: flex; flex-direction: column; align-items: center;
  padding: 64px 20px; text-align: center;
}
.badge {
  width: 68px; height: 68px; border-radius: 50%;
  background: var(--primary-soft);
  color: var(--primary);
  display: flex; align-items: center; justify-content: center;
  margin-bottom: 18px;
  box-shadow: inset 0 0 0 1px rgba(255, 255, 255, .6);
}
.text { color: var(--text-secondary); font-size: 14px; }
.hint { color: var(--muted); font-size: 12px; margin-top: 6px; max-width: 420px; }
</style>
