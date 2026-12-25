<script setup lang="ts">
defineProps<{
  label: string
  value: string | number
  hint?: string
  tone?: 'default' | 'good' | 'bad' | 'warn'
}>()

const tones = {
  default: 'text-neutral-900 dark:text-neutral-100',
  good: 'text-emerald-600 dark:text-emerald-400',
  bad: 'text-rose-600 dark:text-rose-400',
  warn: 'text-amber-600 dark:text-amber-400',
}
const dots = {
  default: 'bg-brand-600 dark:bg-brand-400',
  good: 'bg-emerald-500',
  bad: 'bg-rose-500',
  warn: 'bg-amber-500',
}
</script>

<template>
  <div class="card stat px-4 py-3" :class="`stat-${tone ?? 'default'}`">
    <p class="flex items-center gap-1.5 text-xs font-medium text-neutral-500 dark:text-neutral-400">
      <span class="dot-live h-1.5 w-1.5 rounded-full" :class="dots[tone ?? 'default']" />
      {{ label }}
    </p>
    <p class="mt-1 text-2xl font-semibold tabular-nums tracking-tight" :class="tones[tone ?? 'default']">
      {{ value }}
    </p>
    <p v-if="hint" class="text-[11px] text-neutral-400 dark:text-neutral-500">{{ hint }}</p>
  </div>
</template>
