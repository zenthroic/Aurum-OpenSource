<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'

defineProps<{ title: string }>()
const emit = defineEmits<{ close: [] }>()

const dialog = ref<HTMLElement | null>(null)
let previous: HTMLElement | null = null

function onKey(e: KeyboardEvent) {
  if (e.key === 'Escape') emit('close')
}
onMounted(() => {
  previous = document.activeElement as HTMLElement | null
  document.addEventListener('keydown', onKey)
  document.body.style.overflow = 'hidden'
  const first = dialog.value?.querySelector<HTMLElement>('input, select, textarea, button[type="submit"]')
  ;(first ?? dialog.value)?.focus()
})
onUnmounted(() => {
  document.removeEventListener('keydown', onKey)
  document.body.style.overflow = ''
  previous?.focus?.()
})
</script>

<template>
  <!-- Teleported to #app so no page wrapper (animation, stacking context, sticky header) can clip or cover it. -->
  <Teleport to="#app">
    <div class="fixed inset-0 z-50 flex items-center justify-center overflow-y-auto bg-black/40 p-3" @click.self="emit('close')">
      <div
        ref="dialog"
        tabindex="-1"
        class="max-h-[calc(100dvh-1.5rem)] w-full max-w-sm overflow-y-auto rounded-lg border border-neutral-200 bg-white p-4 shadow-pop outline-none dark:border-neutral-700 dark:bg-neutral-900 sm:p-5"
        role="dialog"
        aria-modal="true"
        :aria-label="title"
      >
        <h2 class="text-[15px] font-semibold">{{ title }}</h2>
        <div class="mt-3">
          <slot />
        </div>
      </div>
    </div>
  </Teleport>
</template>
