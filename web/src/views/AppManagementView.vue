<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { api, ApiClientError } from '@/api/client'
import type { AppManagementData } from '@/api/types'

const loading = ref(true)
const error = ref('')
const appName = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    const res = await api.get<AppManagementData>('/app-management')
    appName.value = res.app_name
    nameInput.value = res.app_name
  } catch (e) {
    error.value = e instanceof ApiClientError ? e.message : 'Failed to load'
  } finally {
    loading.value = false
  }
}
onMounted(load)

function fieldMsg(e: unknown, field: string): string | null {
  if (e instanceof ApiClientError && e.details && field in e.details) {
    return `${field.replace(/_/g, ' ')} ${String(e.details[field])}`.replace(/^./, (c) => c.toUpperCase())
  }
  return null
}
const errMsg = (e: unknown) => (e instanceof ApiClientError ? e.message : 'Something went wrong')

// ---- App name --------------------------------------------------------------

const nameInput = ref('')
const nameBusy = ref(false)
const nameError = ref('')
const nameOk = ref('')

async function saveName() {
  if (nameBusy.value) return
  nameBusy.value = true
  nameError.value = ''
  nameOk.value = ''
  try {
    const res = await api.post<{ app_name: string }>('/app-management/name', { app_name: nameInput.value })
    appName.value = res.app_name
    nameInput.value = res.app_name
    nameOk.value = 'App name saved.'
  } catch (e) {
    nameError.value = fieldMsg(e, 'app_name') ?? errMsg(e)
  } finally {
    nameBusy.value = false
  }
}
</script>

<template>
  <div class="mx-auto max-w-3xl space-y-4">
    <div v-if="loading" class="card h-48 animate-pulse" />

    <div v-else-if="error" class="card p-6 text-center">
      <p class="text-sm text-rose-600 dark:text-rose-400">{{ error }}</p>
      <button type="button" class="btn-primary mt-4" @click="load">Retry</button>
    </div>

    <template v-else>
      <!-- App Name -->
      <section class="card p-4 sm:p-5">
        <p class="text-sm text-neutral-500 dark:text-neutral-400">Current app name</p>
        <p class="mt-1 text-xl font-semibold">{{ appName }}</p>
        <form class="mt-5 space-y-4" @submit.prevent="saveName">
          <div>
            <label for="app_name" class="field-label">Change app name</label>
            <input id="app_name" v-model="nameInput" class="input" type="text" maxlength="64" autocomplete="off" />
          </div>
          <p v-if="nameError" class="rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-700 dark:bg-rose-500/10 dark:text-rose-300" role="alert">{{ nameError }}</p>
          <p v-if="nameOk" class="rounded-lg bg-emerald-50 px-3 py-2 text-sm text-emerald-700 dark:bg-emerald-500/10 dark:text-emerald-300" role="status">{{ nameOk }}</p>
          <button type="submit" class="btn-primary" :disabled="nameBusy || !nameInput.trim() || nameInput.trim() === appName">
            {{ nameBusy ? 'Saving…' : 'Save' }}
          </button>
        </form>
      </section>
    </template>
  </div>
</template>
