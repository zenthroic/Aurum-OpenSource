<script setup lang="ts">
import { useThemeStore } from '@/stores/theme'

const theme = useThemeStore()
</script>

<template>
  <button
    type="button"
    class="btn-ghost !w-8 !px-0"
    :aria-label="theme.dark ? 'Switch to light theme' : 'Switch to dark theme'"
    @click="theme.toggle()"
  >
    <!-- Sun -->
    <svg v-if="theme.dark" xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" class="h-[18px] w-[18px] shrink-0" aria-hidden="true">
      <circle cx="12" cy="12" r="4.6" fill="currentColor" stroke="currentColor" stroke-width="1.2" />
      <g stroke="currentColor" stroke-width="1.8" stroke-linecap="round">
        <path d="M12 2.5v2.6" />
        <path d="M12 18.9v2.6" />
        <path d="M2.5 12h2.6" />
        <path d="M18.9 12h2.6" />
        <path d="M5.28 5.28l1.84 1.84" />
        <path d="M16.88 16.88l1.84 1.84" />
        <path d="M5.28 18.72l1.84-1.84" />
        <path d="M16.88 7.12l1.84-1.84" />
      </g>
    </svg>
    <!-- Moon -->
    <svg v-else xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" class="h-[18px] w-[18px] shrink-0" aria-hidden="true">
      <path d="M20.4 14.6A8.6 8.6 0 0 1 9.4 3.6a8.6 8.6 0 1 0 11 11z" fill="currentColor" stroke="currentColor" stroke-width="1.2" stroke-linejoin="round" />
      <path d="M17.2 3.2l.55 1.45 1.45.55-1.45.55-.55 1.45-.55-1.45-1.45-.55 1.45-.55z" fill="currentColor" />
      <path d="M20.6 8.4l.35.9.9.35-.9.35-.35.9-.35-.9-.9-.35.9-.35z" fill="currentColor" />
    </svg>
  </button>
</template>
