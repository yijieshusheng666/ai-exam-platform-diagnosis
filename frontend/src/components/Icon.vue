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
  bell: { paths: ['M18 10a6 6 0 0 0-12 0c0 5-2.5 6-2.5 7h17c0-1-2.5-2-2.5-7', 'M10 20q2 3 4 0'] },
  menu: { paths: ['M3 5h18M3 12h18M3 19h18'] },
  home: { paths: ['M3 10.5 12 3l9 7.5', 'M5.5 9.5V20h13V9.5', 'M9.5 20v-6h5v6'] },
  exam: { paths: ['M8 4H5v18h14V4h-3 M9 2h6v4H9z M8 10h8 M8 14h6 M8 18h4'] },
  report: { paths: ['M4 20h16', 'M7 20v-7', 'M12 20V7', 'M17 20v-10'] },
  wrong: { paths: ['M5 4h14v12H5z', 'M9 9l5 5', 'M14 9l-5 5', 'M9 20h6'] },
  practice: { paths: ['M3 21l1-5L17 3a2.8 2.8 0 0 1 4 4L8 20z M14 6l4 4 M4 16l4 4'] },
  bank: { paths: ['M20 21H6a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h14z M4 19a2 2 0 0 1 2-2h14'] },
  review: { paths: ['M5 2h9l5 5v15H5z M14 2v6h5 M8 12h8 M8 16h8 M8 8h2'] },
  tree: { paths: ['M9 17c0-3-3.5-3.5-3.5-8a6.5 6.5 0 0 1 13 0c0 4.5-3.5 5-3.5 8z M10 20h4 M11 22h2 M2 9h1 M21 9h1 M3 3l1 1 M20 4l1-1'] },
  paper: { paths: ['M9 21H4V3h10l4 4v2 M13 3v5h5 M7 8h3 M7 12h5 M7 16h2 M12 21l1-4 6-6 3 3-6 6z'] },
  calendar: { paths: ['M4 6h16v14H4z', 'M4 10h16', 'M8 3v4', 'M16 3v4'] },
  grading: { paths: ['M4 20l4.5-1.2L19 8.3 15.7 5 5.2 15.5z', 'M14 6.7l3.3 3.3'] },
  chart: { paths: ['M4 20h16', 'M6 20V11', 'M11 20V5', 'M16 20v-6'] },
  layers: { paths: ['M10 13a5 5 0 0 0 7 0l4-4a5 5 0 0 0-7-7l-2 2 M14 11a5 5 0 0 0-7 0l-4 4a5 5 0 0 0 7 7l2-2'] },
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
