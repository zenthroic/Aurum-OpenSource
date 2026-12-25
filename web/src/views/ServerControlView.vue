<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { api, ApiClientError } from '@/api/client'
import type { ServerControlData, ServiceStatus } from '@/api/types'

const STATUSES: ServiceStatus[] = ['online', 'maintenance', 'offline']

const data = ref<ServerControlData | null>(null)
const loading = ref(true)
const error = ref('')

const form = ref({ server_name: '', server_status: 'online' as ServiceStatus, server_message: '', app_name: '', app_status: 'online' as ServiceStatus, app_message: '' })
const busy = ref(false)
const fields = ref<Record<string, string>>({})
const formError = ref('')
const ok = ref('')

const dirty = computed(
  () =>
    !!data.value &&
    (form.value.server_name.trim() !== data.value.server_name ||
      form.value.server_status !== data.value.server_status ||
      (form.value.server_status !== 'online' && form.value.server_message.trim() !== data.value.server_message) ||
      form.value.app_name.trim() !== data.value.app_name ||
      form.value.app_status !== data.value.app_status ||
      (form.value.app_status !== 'online' && form.value.app_message.trim() !== data.value.app_message)),
)

const badge: Record<ServiceStatus, string> = {
  online: 'bg-emerald-50 text-emerald-700 dark:bg-emerald-500/10 dark:text-emerald-300',
  maintenance: 'bg-amber-50 text-amber-700 dark:bg-amber-500/10 dark:text-amber-300',
  offline: 'bg-rose-50 text-rose-700 dark:bg-rose-500/10 dark:text-rose-300',
}

function fill(d: ServerControlData) {
  data.value = d
  form.value = { server_name: d.server_name, server_status: d.server_status, server_message: d.server_message, app_name: d.app_name, app_status: d.app_status, app_message: d.app_message }
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    fill(await api.get<ServerControlData>('/server-control'))
  } catch (e) {
    error.value = e instanceof ApiClientError ? e.message : 'Failed to load'
  } finally {
    loading.value = false
  }
}
onMounted(load)

async function save() {
  if (busy.value || !dirty.value) return
  busy.value = true
  fields.value = {}
  formError.value = ''
  ok.value = ''
  try {
    fill(
      await api.post<ServerControlData>('/server-control', {
        server_name: form.value.server_name.trim(),
        server_status: form.value.server_status,
        server_message: form.value.server_status === 'online' ? '' : form.value.server_message.trim(),
        app_name: form.value.app_name.trim(),
        app_status: form.value.app_status,
        app_message: form.value.app_status === 'online' ? '' : form.value.app_message.trim(),
      }),
    )
    ok.value = 'Changes saved.'
  } catch (e) {
    if (e instanceof ApiClientError && e.code === 'validation_failed' && e.details) {
      fields.value = Object.fromEntries(
        Object.entries(e.details).map(([k, v]) => [k, `${k.replace(/_/g, ' ')} ${String(v)}`.replace(/^./, (c) => c.toUpperCase())]),
      )
    } else {
      formError.value = e instanceof ApiClientError ? e.message : 'Something went wrong'
    }
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <div class="mx-auto max-w-2xl space-y-4">
    <div v-if="loading" class="card h-48 animate-pulse" />

    <div v-else-if="error" class="card p-6 text-center">
      <p class="text-sm text-rose-600 dark:text-rose-400">{{ error }}</p>
      <button type="button" class="btn-primary mt-4" @click="load">Retry</button>
    </div>

    <template v-else-if="data">
      <section class="card divide-y divide-neutral-100 dark:divide-neutral-800">
        <div class="flex items-center justify-between gap-4 px-4 py-2.5 text-sm">
          <span class="text-neutral-500 dark:text-neutral-400">Server</span>
          <span class="flex min-w-0 items-center gap-3">
            <span class="truncate font-semibold">{{ data.server_name }}</span>
            <span class="rounded-full px-2.5 py-0.5 text-xs font-medium capitalize" :class="badge[data.server_status]">{{ data.server_status }}</span>
          </span>
        </div>
        <div v-if="data.server_message" class="px-4 py-2.5 text-sm text-neutral-500 dark:text-neutral-400">{{ data.server_message }}</div>
        <div class="flex items-center justify-between gap-4 px-4 py-2.5 text-sm">
          <span class="text-neutral-500 dark:text-neutral-400">App</span>
          <span class="flex min-w-0 items-center gap-3">
            <span class="truncate font-semibold">{{ data.app_name }}</span>
            <span class="rounded-full px-2.5 py-0.5 text-xs font-medium capitalize" :class="badge[data.app_status]">{{ data.app_status }}</span>
          </span>
        </div>
        <div v-if="data.app_message" class="px-4 py-2.5 text-sm text-neutral-500 dark:text-neutral-400">{{ data.app_message }}</div>
      </section>

      <p
        v-if="!data.can_edit"
        class="mx-auto w-fit rounded-full bg-neutral-100 px-3 py-1 text-xs font-medium text-neutral-600 dark:bg-neutral-800 dark:text-neutral-300"
      >
        Read only for your role
      </p>

      <form v-else class="card space-y-4 p-4 sm:p-5" novalidate @submit.prevent="save">
        <h2 class="text-[14px] font-semibold">Edit</h2>

        <div class="grid gap-4 sm:grid-cols-2">
          <div>
            <label for="server_name" class="field-label">Server name</label>
            <input id="server_name" v-model="form.server_name" class="input" type="text" maxlength="64" autocomplete="off" />
            <p v-if="fields.server_name" class="mt-1 text-xs text-rose-600 dark:text-rose-400">{{ fields.server_name }}</p>
          </div>
          <div>
            <label for="server_status" class="field-label">Server status</label>
            <select id="server_status" v-model="form.server_status" class="input capitalize">
              <option v-for="s in STATUSES" :key="s" :value="s">{{ s }}</option>
            </select>
            <p v-if="fields.server_status" class="mt-1 text-xs text-rose-600 dark:text-rose-400">{{ fields.server_status }}</p>
          </div>
          <div v-if="form.server_status !== 'online'" class="sm:col-span-2">
            <label for="server_message" class="field-label">Message shown in the app</label>
            <input id="server_message" v-model="form.server_message" class="input" type="text" maxlength="200" autocomplete="off" placeholder="Short description (required)" />
            <p v-if="fields.server_message" class="mt-1 text-xs text-rose-600 dark:text-rose-400">{{ fields.server_message }}</p>
          </div>
          <div>
            <label for="app_name" class="field-label">App name</label>
            <input id="app_name" v-model="form.app_name" class="input" type="text" maxlength="64" autocomplete="off" />
            <p v-if="fields.app_name" class="mt-1 text-xs text-rose-600 dark:text-rose-400">{{ fields.app_name }}</p>
          </div>
          <div>
            <label for="app_status" class="field-label">App status</label>
            <select id="app_status" v-model="form.app_status" class="input capitalize">
              <option v-for="s in STATUSES" :key="s" :value="s">{{ s }}</option>
            </select>
            <p v-if="fields.app_status" class="mt-1 text-xs text-rose-600 dark:text-rose-400">{{ fields.app_status }}</p>
          </div>
          <div v-if="form.app_status !== 'online'" class="sm:col-span-2">
            <label for="app_message" class="field-label">App message shown in the app</label>
            <input id="app_message" v-model="form.app_message" class="input" type="text" maxlength="200" autocomplete="off" placeholder="Short description (required)" />
            <p v-if="fields.app_message" class="mt-1 text-xs text-rose-600 dark:text-rose-400">{{ fields.app_message }}</p>
          </div>
        </div>

        <p v-if="formError" class="rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-700 dark:bg-rose-500/10 dark:text-rose-300" role="alert">{{ formError }}</p>
        <p v-if="ok" class="rounded-lg bg-emerald-50 px-3 py-2 text-sm text-emerald-700 dark:bg-emerald-500/10 dark:text-emerald-300" role="status">{{ ok }}</p>

        <button type="submit" class="btn-primary" :disabled="busy || !dirty">{{ busy ? 'Saving…' : 'Save' }}</button>
      </form>
    </template>
  </div>
</template>
