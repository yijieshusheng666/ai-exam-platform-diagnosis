<template>
  <span class="brand"><span aria-hidden="true" class="mark"><i v-for="n in 9" :key="n"></i></span>智学考试<small>v{{ version }}</small></span>
</template>

<script setup>
import { version } from '../../package.json'
</script>

<style scoped>
.brand { display: inline-flex; align-items: center; white-space: nowrap; gap: 10px; color: var(--text); font-weight: 650; font-size: 18px; }
.mark { width: 32px; height: 32px; display: grid; grid-template-columns: repeat(3,1fr); gap: 2px; }
.mark i { background: var(--primary); border-radius: 2px; }
small { font-weight: 400; font-size: 12px; color: var(--text-secondary); padding: 1px 9px; background: #efeeea; border-radius: 20px; margin-left: 4px; }
</style>
