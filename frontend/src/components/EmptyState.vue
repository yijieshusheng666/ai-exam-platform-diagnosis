<template>
  <div class="empty-state">
    <div class="badge">
      <Icon :name="icon" :size="44" :stroke="1.3" />
    </div>
    <div class="text">{{ text }}</div>
    <div v-if="hint" class="hint">{{ hint }}</div>
    <slot />
  </div>
</template>

<script setup>
import Icon from './Icon.vue'

/**
 * 空状态：浅蓝圆形徽章 + 线性图标 + 说明文字，
 * 对应参考图「没有教授的课程」那种居中留白的处理。
 */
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
  width: 112px; height: 112px; border-radius: 50%;
  background: linear-gradient(160deg, #e4eefc, #d6e6fb);
  color: #fff;
  display: flex; align-items: center; justify-content: center;
  margin-bottom: 18px;
  box-shadow: inset 0 0 0 1px rgba(255, 255, 255, .6);
}
.badge :deep(.icon) { color: #fff; filter: drop-shadow(0 1px 1px rgba(60, 110, 190, .25)); }
.text { color: var(--text-secondary); font-size: 14px; }
.hint { color: var(--muted); font-size: 12px; margin-top: 6px; max-width: 420px; }
</style>
