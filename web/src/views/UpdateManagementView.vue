<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { api, ApiClientError } from '@/api/client'

interface UpdateData {
  version: string
  update_link: string
  mode: 'link' | 'upload' | null
  apk: { name: string; size: number } | null
}

const current = ref<UpdateData | null>(null)
const loading = ref(true)
const error = ref('')

const version = ref('')
const link = ref('')
const mode = ref<'link' | 'upload'>('link')
const apkFile = ref<File | null>(null)
const picker = ref<HTMLInputElement | null>(null)
const progress = ref(0)
const busy = ref(false)
const fields = ref<Record<string, string>>({})
const formError = ref('')
const ok = ref('')

// 1-6 dot-separated numbers: 2, 1.5, 1.2.3, 1.2.3.4 ... (missing parts count as 0)
const VERSION_RE = /^\d{1,6}(\.\d{1,6}){0,5}$/
const parse = (v: string) => v.split('.').map(Number)

function compare(a: string, b: string): number {
  const x = parse(a)
  const y = parse(b)
  const n = Math.max(x.length, y.length)
  for (let i = 0; i < n; i++) {
    const p = x[i] ?? 0
    const q = y[i] ?? 0
    if (p !== q) return p > q ? 1 : -1
  }
  return 0
}

const validVersion = computed(() => VERSION_RE.test(version.value.trim()))
const isNewer = computed(
  () => !!current.value && validVersion.value && compare(version.value.trim(), current.value.version) > 0,
)
const hasSource = computed(() => (mode.value === 'link' ? !!link.value.trim() : !!apkFile.value))
const canSave = computed(() => !busy.value && validVersion.value && (!isNewer.value || hasSource.value))

function fmtSize(bytes: number) {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}

function resetSource() {
  link.value = ''
  apkFile.value = null
  progress.value = 0
  if (picker.value) picker.value.value = ''
}

function onPick(e: Event) {
  const input = e.target as HTMLInputElement
  apkFile.value = input.files?.[0] ?? null
  fields.value = {}
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    current.value = await api.get<UpdateData>('/update-management')
    version.value = current.value.version
    mode.value = current.value.mode ?? 'link'
    resetSource()
  } catch (e) {
    error.value = e instanceof ApiClientError ? e.message : 'Failed to load'
  } finally {
    loading.value = false
  }
}
onMounted(load)

async function save() {
  if (!canSave.value) return
  busy.value = true
  fields.value = {}
  formError.value = ''
  ok.value = ''
  progress.value = 0
  try {
    const v = version.value.trim()
    if (isNewer.value && mode.value === 'upload' && apkFile.value) {
      current.value = await api.upload<UpdateData>('/update-management', apkFile.value, (p) => (progress.value = p), { version: v }, 'apk')
    } else {
      const body: Record<string, string> = { version: v }
      if (isNewer.value && mode.value === 'link') body.update_link = link.value.trim()
      current.value = await api.post<UpdateData>('/update-management', body)
    }
    version.value = current.value.version
    mode.value = current.value.mode ?? 'link'
    resetSource()
    ok.value = 'Update settings saved.'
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

    <template v-else-if="current">
      <section class="card divide-y divide-neutral-100 dark:divide-neutral-800">
        <div class="flex items-center justify-between gap-4 px-4 py-2.5 text-sm">
          <span class="text-neutral-500 dark:text-neutral-400">Current version</span>
          <span class="font-mono font-semibold">{{ current.version }}</span>
        </div>
        <div class="flex items-center justify-between gap-4 px-4 py-2.5 text-sm">
          <span class="text-neutral-500 dark:text-neutral-400">Update source</span>
          <span v-if="current.mode === 'upload' && current.apk" class="min-w-0 truncate font-medium">
            APK · {{ current.apk.name }}
            <span class="font-normal text-neutral-400">({{ fmtSize(current.apk.size) }})</span>
          </span>
          <a
            v-else-if="current.update_link"
            :href="current.update_link"
            target="_blank"
            rel="noopener noreferrer"
            class="min-w-0 truncate font-medium text-brand-600 hover:underline dark:text-brand-500"
          >
            {{ current.update_link }}
          </a>
          <span v-else class="text-neutral-400">Not set</span>
        </div>
        <div v-if="current.mode === 'upload' && current.update_link" class="flex items-center justify-between gap-4 px-4 py-2.5 text-sm">
          <span class="text-neutral-500 dark:text-neutral-400">Download link</span>
          <a
            :href="current.update_link"
            target="_blank"
            rel="noopener noreferrer"
            class="min-w-0 truncate font-medium text-brand-600 hover:underline dark:text-brand-500"
          >
            {{ current.update_link }}
          </a>
        </div>
      </section>

      <form class="card space-y-4 p-4 sm:p-5" novalidate @submit.prevent="save">
        <h2 class="text-[14px] font-semibold">Change version</h2>

        <div>
          <label for="version" class="field-label">New version</label>
          <input id="version" v-model="version" class="input font-mono" type="text" placeholder="1.2.0" autocomplete="off" />
          <p v-if="version.trim() && !validVersion" class="mt-1 text-xs text-neutral-500 dark:text-neutral-400">
            Use numbers separated by dots, like 2, 1.5, 1.2.3 or 1.2.3.4.
          </p>
          <p v-if="fields.version" class="mt-1 text-xs text-rose-600 dark:text-rose-400">{{ fields.version }}</p>
        </div>

        <!-- Only when the entered version is higher than the current one -->
        <div v-if="isNewer" class="space-y-3">
          <div class="grid grid-cols-2 gap-0.5 rounded-md bg-neutral-100 p-0.5 dark:bg-neutral-800" role="tablist">
            <button
              type="button"
              role="tab"
              :aria-selected="mode === 'link'"
              class="h-7 rounded text-[13px] font-medium transition-colors"
              :class="mode === 'link' ? 'bg-white shadow-card dark:bg-neutral-900' : 'text-neutral-500 dark:text-neutral-400'"
              @click="mode = 'link'"
            >
              Link
            </button>
            <button
              type="button"
              role="tab"
              :aria-selected="mode === 'upload'"
              class="h-7 rounded text-[13px] font-medium transition-colors"
              :class="mode === 'upload' ? 'bg-white shadow-card dark:bg-neutral-900' : 'text-neutral-500 dark:text-neutral-400'"
              @click="mode = 'upload'"
            >
              Upload APK
            </button>
          </div>

          <div v-if="mode === 'link'">
            <label for="link" class="field-label">
              Update link
              <span class="font-normal text-rose-600 dark:text-rose-400">*</span>
            </label>
            <input id="link" v-model="link" class="input" type="url" placeholder="https://…" autocomplete="off" spellcheck="false" />
            <p v-if="fields.update_link" class="mt-1 text-xs text-rose-600 dark:text-rose-400">{{ fields.update_link }}</p>
          </div>

          <div v-else>
            <label for="apk" class="field-label">
              APK file
              <span class="font-normal text-rose-600 dark:text-rose-400">*</span>
            </label>
            <input id="apk" ref="picker" class="input" type="file" accept=".apk,application/vnd.android.package-archive" @change="onPick" />
            <p class="mt-1 text-xs text-neutral-500 dark:text-neutral-400">
              <template v-if="apkFile">{{ apkFile.name }} · {{ fmtSize(apkFile.size) }}</template>
              <template v-else>Up to 100 MB. A download link is created for you.</template>
            </p>
            <div
              v-if="busy && progress > 0"
              class="mt-2 h-1.5 overflow-hidden rounded-full bg-neutral-200 dark:bg-neutral-800"
              role="progressbar"
              :aria-valuenow="progress"
              aria-valuemin="0"
              aria-valuemax="100"
            >
              <div class="h-full bg-brand-600 transition-all" :style="{ width: progress + '%' }" />
            </div>
            <p v-if="fields.apk" class="mt-1 text-xs text-rose-600 dark:text-rose-400">{{ fields.apk }}</p>
            <p v-if="fields.update_link" class="mt-1 text-xs text-rose-600 dark:text-rose-400">{{ fields.update_link }}</p>
          </div>
        </div>
        <p v-else-if="validVersion" class="text-xs text-neutral-500 dark:text-neutral-400">
          Same or lower than the current version, so no update link or APK is needed. The existing one is kept.
        </p>

        <p v-if="formError" class="rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-700 dark:bg-rose-500/10 dark:text-rose-300" role="alert">{{ formError }}</p>
        <p v-if="ok" class="rounded-lg bg-emerald-50 px-3 py-2 text-sm text-emerald-700 dark:bg-emerald-500/10 dark:text-emerald-300" role="status">{{ ok }}</p>

        <button type="submit" class="btn-primary" :disabled="!canSave">
          {{ busy ? (mode === 'upload' && isNewer ? `Uploading… ${progress}%` : 'Saving…') : 'Save' }}
        </button>
      </form>
    </template>
  </div>
</template>
