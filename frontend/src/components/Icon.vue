<template>
  <svg class="icon" :width="size" :height="size" viewBox="0 0 24 24" fill="none"
    stroke="currentColor" :stroke-width="stroke" stroke-linecap="round" stroke-linejoin="round"
    aria-hidden="true">
    <path v-for="(d, i) in paths" :key="i" :d="d" />
    <circle v-for="(c, i) in circles" :key="'c' + i" :cx="c[0]" :cy="c[1]" :r="c[2]" />
  </svg>
</template>

<script setup>
import { computed } from 'vue'

/**
 * 线性图标集：统一 24×24 网格、1.6 描边、圆角端点，
 * 对应参考图侧栏那种克制的线条图标语言。
 */
const props = defineProps({
  name: { type: String, required: true },
  size: { type: [Number, String], default: 20 },
  stroke: { type: [Number, String], default: 1.6 }
})

const SHAPES = {
  home: { paths: ['M3 10.5 12 3l9 7.5', 'M5.5 9.5V20h13V9.5', 'M9.5 20v-6h5v6'] },
  exam: { paths: ['M6 3h9l4 4v14H6z', 'M15 3v4h4', 'M9 12h7', 'M9 16h5'] },
  report: { paths: ['M4 20h16', 'M7 20v-7', 'M12 20V7', 'M17 20v-10'] },
  wrong: { paths: ['M5 4h14v12H5z', 'M9 9l5 5', 'M14 9l-5 5', 'M9 20h6'] },
  practice: { paths: ['M12 3v18', 'M5 8l7-5 7 5', 'M5 8v6l7 5 7-5V8'] },
  bank: { paths: ['M4 5h16v14H4z', 'M8 9h8', 'M8 13h8', 'M8 17h5'] },
  review: { paths: ['M9 12l2.2 2.2L16 9.5', 'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18z'] },
  tree: { paths: ['M12 3v5', 'M6 21v-5', 'M18 21v-5', 'M6 16h12', 'M12 8v8', 'M9 3h6v5H9z'] },
  paper: { paths: ['M6 3h8l4 4v14H6z', 'M14 3v4h4', 'M9 11h6', 'M9 15h6'] },
  calendar: { paths: ['M4 6h16v14H4z', 'M4 10h16', 'M8 3v4', 'M16 3v4'] },
  grading: { paths: ['M4 20l4.5-1.2L19 8.3 15.7 5 5.2 15.5z', 'M14 6.7l3.3 3.3'] },
  chart: { paths: ['M4 20h16', 'M6 20V11', 'M11 20V5', 'M16 20v-6'] },
  layers: { paths: ['M12 3l9 5-9 5-9-5z', 'M3 13l9 5 9-5', 'M3 17.5l9 5 9-5'] },
  users: { paths: ['M9 11a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7z', 'M3 20c0-3.3 2.7-6 6-6s6 2.7 6 6', 'M16 4.5a3.5 3.5 0 0 1 0 6.6', 'M18 14.2c1.8.8 3 2.7 3 5.8'] },
  shield: { paths: ['M12 3l7.5 3v6c0 4.4-3.1 8.2-7.5 9.5C7.6 20.2 4.5 16.4 4.5 12V6z', 'M9 12l2.2 2.2L15.2 10'] },
  logout: { paths: ['M14 4H6v16h8', 'M10 12h10', 'M17 8.5l3.5 3.5-3.5 3.5'] },
  plus: { paths: ['M12 5v14', 'M5 12h14'] },
  download: { paths: ['M12 4v11', 'M7.5 10.5 12 15l4.5-4.5', 'M5 19h14'] },
  refresh: { paths: ['M20 12a8 8 0 1 1-2.6-5.9', 'M20 4v4.5h-4.5'] },
  search: { paths: ['M11 18a7 7 0 1 0 0-14 7 7 0 0 0 0 14z', 'M16.5 16.5 21 21'] },
  play: { paths: ['M8 5.5v13l10.5-6.5z'] },
  clock: { paths: ['M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18z', 'M12 7.5V12l3 2'] },
  flag: { paths: ['M6 21V4', 'M6 5h11l-2 4 2 4H6'] },
  user: { paths: ['M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8z', 'M4.5 20.5c0-4.1 3.4-7.5 7.5-7.5s7.5 3.4 7.5 7.5'] },
  check: { paths: ['M5 12.5l4.5 4.5L19 7.5'] },
  alert: { paths: ['M12 4l9 16H3z', 'M12 10v4', 'M12 17.2v.1'] },
  upload: { paths: ['M12 15V4', 'M7.5 8.5 12 4l4.5 4.5', 'M5 19h14'] },
  lock: { paths: ['M6 11h12v9H6z', 'M9 11V8a3 3 0 0 1 6 0v3'] },
  empty: { paths: ['M5 6h14v12H5z', 'M9 10h6', 'M9 14h4'] }
}

const shape = computed(() => SHAPES[props.name] || SHAPES.empty)
const paths = computed(() => shape.value.paths || [])
const circles = computed(() => shape.value.circles || [])
</script>

<style scoped>
.icon { display: inline-block; vertical-align: middle; flex-shrink: 0; }
</style>
