<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { api, ApiClientError } from '@/api/client'
import type { DashboardResponse } from '@/api/types'
import StatCard from '@/components/StatCard.vue'
import { useAuthStore } from '@/stores/auth'

type Tone = 'default' | 'good' | 'bad' | 'warn'
interface Card {
  label: string
  value: string | number
  hint?: string
  tone?: Tone
}

const auth = useAuthStore()
const name = computed(() => auth.user?.username ?? '')
const initial = computed(() => name.value.charAt(0).toUpperCase() || 'A')
const data = ref<DashboardResponse | null>(null)
const loading = ref(true)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await api.get<DashboardResponse>('/dashboard')
  } catch (e) {
    error.value = e instanceof ApiClientError ? e.message : 'Failed to load dashboard'
  } finally {
    loading.value = false
  }
}

function formatDate(iso: unknown): string {
  if (typeof iso !== 'string') return 'No expiry'
  return new Date(iso).toLocaleDateString(undefined, { year: 'numeric', month: 'short', day: 'numeric' })
}

const cards = computed<Card[]>(() => {
  if (!data.value) return []
  const c = data.value.cards
  switch (data.value.role) {
    case 'owner':
    case 'admin':
      return [
        { label: 'Total users', value: Number(c.total_users) },
        { label: 'Active', value: Number(c.active), tone: 'good' },
        { label: 'Banned', value: Number(c.banned), tone: 'bad' },
        { label: 'Expired', value: Number(c.expired), tone: 'warn' },
        { label: 'Resellers', value: Number(c.resellers) },
      ]
    case 'reseller':
      return [
        { label: 'Own users', value: Number(c.own_users) },
        { label: 'Active', value: Number(c.active), tone: 'good' },
        { label: 'Expired', value: Number(c.expired), tone: 'warn' },
        { label: 'Balance', value: Number(c.balance), hint: 'credits' },
      ]
    default: {
      const status = String(c.status)
      const days = c.days_remaining
      return [
        { label: 'Expiry date', value: formatDate(c.expires_at) },
        {
          label: 'Days remaining',
          value: typeof days === 'number' ? days : '∞',
          tone: typeof days === 'number' && days <= 3 ? 'warn' : 'default',
        },
        {
          label: 'Status',
          value: status.charAt(0).toUpperCase() + status.slice(1),
          tone: status === 'active' ? 'good' : 'bad',
        },
      ]
    }
  }
})

onMounted(load)
</script>

<template>
  <div>
    <div class="hello">
      <span class="hello-avatar">{{ initial }}</span>
      <div class="min-w-0 leading-tight">
        <p class="text-xs font-medium text-neutral-500 dark:text-neutral-400">Welcome back</p>
        <p class="truncate text-xl font-bold tracking-tight">{{ name }}</p>
      </div>
    </div>
    <div v-if="loading" class="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
      <div v-for="n in 4" :key="n" class="card h-[74px] animate-pulse" />
    </div>

    <div v-else-if="error" class="card mx-auto max-w-md p-6 text-center">
      <p class="text-sm text-rose-600 dark:text-rose-400">{{ error }}</p>
      <button type="button" class="btn-primary mt-4" @click="load">Retry</button>
    </div>

    <div v-else class="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
      <StatCard v-for="card in cards" :key="card.label" v-bind="card" />
    </div>
  </div>
</template>
