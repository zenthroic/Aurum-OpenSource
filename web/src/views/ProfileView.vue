<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { api, ApiClientError } from '@/api/client'
import type { Profile } from '@/api/types'
import { useAuthStore } from '@/stores/auth'
import Modal from '@/components/Modal.vue'

const auth = useAuthStore()

const profile = ref<Profile | null>(null)
const loading = ref(true)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    profile.value = (await api.get<{ user: Profile }>('/profile')).user
  } catch (e) {
    error.value = e instanceof ApiClientError ? e.message : 'Failed to load profile'
  } finally {
    loading.value = false
  }
}
onMounted(load)

function fmtDate(iso: string | null) {
  if (!iso) return '—'
  return new Date(iso).toLocaleDateString(undefined, { year: 'numeric', month: 'short', day: 'numeric' })
}

const statusLabel = computed(() => {
  const p = profile.value
  if (!p) return ''
  if (p.status === 'banned') return 'Banned'
  return p.days_remaining === 0 ? 'Expired' : 'Active'
})

const rows = computed(() => {
  const p = profile.value
  if (!p) return []
  return [
    ['Username', p.username],
    ['Role', p.role.charAt(0).toUpperCase() + p.role.slice(1)],
    ['Status', statusLabel.value],
    ['Register date', fmtDate(p.registered_at)],
    ['Expiry', fmtDate(p.expires_at)],
    ['Days remaining', p.days_remaining === null ? '∞' : String(p.days_remaining)],
    ['Devices', `${p.devices_used} / ${p.max_devices}`],
    ['Resets', `${p.reset_used} / ${p.max_reset}`],
  ]
})

const resetsLeft = computed(() => (profile.value ? profile.value.max_reset - profile.value.reset_used : 0))

// ---- avatar ----------------------------------------------------------------

const AVATAR_MAX = 2 * 1024 * 1024
const avatarInput = ref<HTMLInputElement | null>(null)
const avatarBusy = ref(false)
const avatarError = ref('')
const avatarOk = ref('')
const avatarSrc = computed(() => (profile.value?.avatar ? `/api/profile/avatar?v=${profile.value.avatar}` : ''))

async function onAvatarPick(e: Event) {
  const input = e.target as HTMLInputElement
  const file = input.files?.[0] ?? null
  input.value = ''
  if (!file || avatarBusy.value) return
  avatarError.value = ''
  avatarOk.value = ''
  if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.type)) {
    avatarError.value = 'Use a JPG, PNG or WEBP image.'
    return
  }
  if (file.size > AVATAR_MAX) {
    avatarError.value = 'Image is larger than 2 MB.'
    return
  }
  avatarBusy.value = true
  try {
    profile.value = (await api.upload<{ user: Profile }>('/profile/avatar', file, undefined, undefined, 'avatar')).user
    avatarOk.value = 'Avatar updated.'
    await auth.fetchMe()
  } catch (err) {
    if (err instanceof ApiClientError) {
      const first = err.details ? Object.values(err.details)[0] : null
      avatarError.value = first ? `${err.message}: ${String(first)}` : err.message
    } else {
      avatarError.value = 'Upload failed'
    }
  } finally {
    avatarBusy.value = false
  }
}

async function removeAvatar() {
  if (avatarBusy.value) return
  avatarBusy.value = true
  avatarError.value = ''
  avatarOk.value = ''
  try {
    profile.value = (await api.delete<{ user: Profile }>('/profile/avatar')).user
    avatarOk.value = 'Avatar removed.'
    await auth.fetchMe()
  } catch (err) {
    avatarError.value = err instanceof ApiClientError ? err.message : 'Something went wrong'
  } finally {
    avatarBusy.value = false
  }
}

// ---- change password -------------------------------------------------------

const pw = reactive({ current: '', next: '', confirm: '' })
const pwLoading = ref(false)
const pwError = ref('')
const pwFields = ref<Record<string, string>>({})
const pwOk = ref('')

async function changePassword() {
  if (pwLoading.value) return
  pwError.value = ''
  pwOk.value = ''
  pwFields.value = {}
  if (pw.next !== pw.confirm) {
    pwFields.value = { confirm: 'Passwords do not match' }
    return
  }
  pwLoading.value = true
  try {
    await api.post('/profile/password', { current_password: pw.current, new_password: pw.next })
    pw.current = pw.next = pw.confirm = ''
    pwOk.value = 'Password changed.'
  } catch (e) {
    if (e instanceof ApiClientError) {
      if (e.code === 'validation_failed' && e.details) {
        pwFields.value = Object.fromEntries(
          Object.entries(e.details).map(([k, v]) => [k, `${k.replace(/_/g, ' ')} ${String(v)}`.replace(/^./, (c) => c.toUpperCase())]),
        )
      } else {
        pwError.value = e.message
      }
    } else {
      pwError.value = 'Something went wrong'
    }
  } finally {
    pwLoading.value = false
  }
}

// ---- reset device ----------------------------------------------------------

const confirmReset = ref(false)
const resetBusy = ref(false)
const resetError = ref('')
const resetOk = ref('')

async function resetDevice() {
  if (resetBusy.value) return
  resetBusy.value = true
  resetError.value = ''
  try {
    profile.value = (await api.post<{ user: Profile }>('/profile/reset-device')).user
    confirmReset.value = false
    resetOk.value = 'Devices cleared.'
    await auth.fetchMe()
  } catch (e) {
    resetError.value = e instanceof ApiClientError ? e.message : 'Something went wrong'
  } finally {
    resetBusy.value = false
  }
}
</script>

<template>
  <div class="mx-auto max-w-2xl space-y-4">
    <div v-if="loading" class="card h-64 animate-pulse" />

    <div v-else-if="error" class="card p-6 text-center">
      <p class="text-sm text-rose-600 dark:text-rose-400">{{ error }}</p>
      <button type="button" class="btn-primary mt-4" @click="load">Retry</button>
    </div>

    <template v-else-if="profile">
      <!-- Avatar -->
      <section class="card flex flex-col items-center gap-4 p-4 sm:flex-row sm:p-5">
        <span class="flex h-20 w-20 shrink-0 items-center justify-center overflow-hidden rounded-full bg-brand-100 text-2xl font-semibold text-brand-700 dark:bg-brand-600/25 dark:text-brand-100">
          <img v-if="avatarSrc" :src="avatarSrc" alt="Your avatar" class="h-full w-full object-cover" />
          <template v-else>{{ profile.username.charAt(0).toUpperCase() }}</template>
        </span>
        <div class="min-w-0 flex-1 text-center sm:text-left">
          <h2 class="text-[14px] font-semibold">Avatar</h2>
          <p class="mt-1 text-sm text-neutral-500 dark:text-neutral-400">JPG, PNG or WEBP, up to 2 MB.</p>
          <input ref="avatarInput" type="file" accept="image/jpeg,image/png,image/webp" class="hidden" @change="onAvatarPick" />
          <div class="mt-3 flex justify-center gap-2 sm:justify-start">
            <button type="button" class="btn-primary" :disabled="avatarBusy" @click="avatarInput?.click()">
              {{ avatarBusy ? 'Working…' : avatarSrc ? 'Change' : 'Upload' }}
            </button>
            <button v-if="avatarSrc" type="button" class="btn-ghost" :disabled="avatarBusy" @click="removeAvatar">Remove</button>
          </div>
          <p v-if="avatarError" class="mt-3 rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-700 dark:bg-rose-500/10 dark:text-rose-300" role="alert">{{ avatarError }}</p>
          <p v-if="avatarOk" class="mt-3 rounded-lg bg-emerald-50 px-3 py-2 text-sm text-emerald-700 dark:bg-emerald-500/10 dark:text-emerald-300" role="status">{{ avatarOk }}</p>
        </div>
      </section>

      <!-- Details -->
      <section class="card divide-y divide-neutral-100 dark:divide-neutral-800">
        <div v-for="[label, value] in rows" :key="label" class="flex items-center justify-between gap-4 px-4 py-2.5 text-sm">
          <span class="text-neutral-500 dark:text-neutral-400">{{ label }}</span>
          <span class="font-medium">{{ value }}</span>
        </div>
      </section>

      <!-- Reset device -->
      <section class="card p-4 sm:p-5">
        <h2 class="text-[14px] font-semibold">Reset device</h2>
        <p class="mt-1 text-sm text-neutral-500 dark:text-neutral-400">
          Clears your device bindings so you can use another device. Uses one reset ({{ resetsLeft }} left). Your device limit stays the same.
        </p>
        <p v-if="resetOk" class="mt-3 rounded-lg bg-emerald-50 px-3 py-2 text-sm text-emerald-700 dark:bg-emerald-500/10 dark:text-emerald-300" role="status">{{ resetOk }}</p>
        <button type="button" class="btn-primary mt-4" :disabled="resetsLeft <= 0" @click="confirmReset = true; resetError = ''; resetOk = ''">
          Reset device
        </button>
        <p v-if="resetsLeft <= 0" class="mt-2 text-xs text-neutral-500 dark:text-neutral-400">No resets left.</p>
      </section>

      <!-- Change password -->
      <section class="card p-4 sm:p-5">
        <h2 class="text-[14px] font-semibold">Change password</h2>
        <form class="mt-4 space-y-4" novalidate @submit.prevent="changePassword">
          <div>
            <label for="cur" class="field-label">Current password</label>
            <input id="cur" v-model="pw.current" class="input" type="password" autocomplete="current-password" />
            <p v-if="pwFields.current_password" class="mt-1 text-xs text-rose-600 dark:text-rose-400">{{ pwFields.current_password }}</p>
          </div>
          <div>
            <label for="new" class="field-label">New password</label>
            <input id="new" v-model="pw.next" class="input" type="password" autocomplete="new-password" />
            <p v-if="pwFields.new_password" class="mt-1 text-xs text-rose-600 dark:text-rose-400">{{ pwFields.new_password }}</p>
          </div>
          <div>
            <label for="conf" class="field-label">Confirm new password</label>
            <input id="conf" v-model="pw.confirm" class="input" type="password" autocomplete="new-password" />
            <p v-if="pwFields.confirm" class="mt-1 text-xs text-rose-600 dark:text-rose-400">{{ pwFields.confirm }}</p>
          </div>
          <p v-if="pwError" class="rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-700 dark:bg-rose-500/10 dark:text-rose-300" role="alert">{{ pwError }}</p>
          <p v-if="pwOk" class="rounded-lg bg-emerald-50 px-3 py-2 text-sm text-emerald-700 dark:bg-emerald-500/10 dark:text-emerald-300" role="status">{{ pwOk }}</p>
          <button type="submit" class="btn-primary" :disabled="pwLoading || !pw.current || !pw.next || !pw.confirm">
            {{ pwLoading ? 'Saving…' : 'Change password' }}
          </button>
        </form>
      </section>
    </template>

    <Modal v-if="confirmReset" title="Reset device" @close="!resetBusy && (confirmReset = false)">
      <p class="text-sm text-neutral-600 dark:text-neutral-300">
        This clears all device bindings and uses one of your resets. You will have {{ resetsLeft - 1 }} left.
      </p>
      <p v-if="resetError" class="mt-3 rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-700 dark:bg-rose-500/10 dark:text-rose-300" role="alert">{{ resetError }}</p>
      <div class="mt-4 flex justify-end gap-2">
        <button type="button" class="btn-ghost" :disabled="resetBusy" @click="confirmReset = false">Cancel</button>
        <button type="button" class="btn-primary" :disabled="resetBusy" @click="resetDevice">{{ resetBusy ? 'Working…' : 'Confirm' }}</button>
      </div>
    </Modal>
  </div>
</template>
