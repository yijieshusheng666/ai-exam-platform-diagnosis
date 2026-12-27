<template>
  <dialog ref="panel" class="modal-backdrop" aria-labelledby="panel-title" @cancel.prevent="emit('close')" @click.self="emit('close')">
    <div class="modal"><slot /></div>
  </dialog>
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref } from 'vue'

const emit = defineEmits(['close'])
const panel = ref(null)
onMounted(() => {
  const title = panel.value.querySelector('.modal-title')
  if (title) {
    title.id = 'panel-title'
    title.tabIndex = -1
  }
  panel.value.showModal()
  title?.focus({ preventScroll: true })
  panel.value.querySelector('.modal').scrollTop = 0
})
onBeforeUnmount(() => panel.value.close())
</script>
