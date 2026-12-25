<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { api, ApiClientError } from '@/api/client'
import type { Role, User } from '@/api/types'
import { useAuthStore } from '@/stores/auth'
import Modal from '@/components/Modal.vue'

const auth = useAuthStore()

const ROLES_BELOW: Record<string, Role[]> = {
  owner: ['admin', 'reseller', 'member'],
  admin: ['reseller', 'member'],
  reseller: ['member'],
}
const roleOptions = computed(() => ROLES_BELOW[auth.role ?? ''] ?? [])

const today = new Date()

function blank() {
  return {
    username: '',
    password: '',
    key: '',
    days: '30',
    role: (roleOptions.value[roleOptions.value.length - 1] ?? 'member') as Role,
    balance: '0',
    max_reset: '0',
    max_devices: '1',
  }
}

const form = reactive(blank())
const loading = ref(false)
const formError = ref('')
const fieldErrors = ref<Record<string, string>>({})
const success = ref('')

// Shown once after a user is created: exactly what was entered (password and key in plain text).
interface Created {
  username: string
  password: string
  key: string
  role: string
  expires: string
  days: number
  max_devices: number
  max_reset: number
  balance: number | null
}
const created = ref<Created | null>(null)
const copied = ref('')

const createdText = computed(() => {
  const c = created.value
  if (!c) return ''
  return [
    `Username: ${c.username}`,
    `Password: ${c.password}`,
    `Key: ${c.key || '-'}`,
    `Role: ${c.role}`,
    `Expires: ${c.expires} (${c.days} days)`,
    `Devices: ${c.max_devices}`,
    `Max resets: ${c.max_reset}`,
    ...(c.balance !== null ? [`Balance: ${c.balance}`] : []),
  ].join('\n')
})

async function copyText(text: string, tag: string) {
  let ok = false
  try {
    await navigator.clipboard.writeText(text)
    ok = true
  } catch {
    // navigator.clipboard is unavailable on plain http: fall back to a hidden textarea.
    const ta = document.createElement('textarea')
    ta.value = text
    ta.setAttribute('readonly', '')
    ta.style.cssText = 'position:fixed;top:0;left:0;opacity:0'
    document.body.appendChild(ta)
    ta.select()
    try { ok = document.execCommand('copy') } catch { ok = false }
    document.body.removeChild(ta)
  }
  copied.value = ok ? tag : 'failed'
  setTimeout(() => { if (copied.value === tag || copied.value === 'failed') copied.value = '' }, 1800)
}

const toInt = (v: string) => (/^\d+$/.test(v.trim()) ? parseInt(v, 10) : NaN)

const registerDate = computed(() => today.toLocaleDateString(undefined, { year: 'numeric', month: 'short', day: 'numeric' }))

const expireDate = computed(() => {
  const d = toInt(form.days)
  if (!Number.isFinite(d) || d < 1) return '—'
  const e = new Date(today)
  e.setDate(e.getDate() + d)
  return e.toLocaleDateString(undefined, { year: 'numeric', month: 'short', day: 'numeric' })
})

const isReseller = computed(() => auth.role === 'reseller')
const cost = computed(() => {
  const d = toInt(form.days)
  const n = toInt(form.max_devices)
  return Number.isFinite(d) && Number.isFinite(n) ? d * n : 0
})
const balance = computed(() => auth.user?.balance ?? 0)
const insufficient = computed(() => isReseller.value && cost.value > balance.value)

function generateKey() {
  const alphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789'
  const bytes = new Uint8Array(20)
  crypto.getRandomValues(bytes)
  const chars = Array.from(bytes, (b) => alphabet[b % alphabet.length])
  form.key = [0, 5, 10, 15].map((i) => chars.slice(i, i + 5).join('')).join('-')
}

async function submit() {
  if (loading.value) return
  formError.value = ''
  success.value = ''
  fieldErrors.value = {}

  if (!form.key.trim()) {
    fieldErrors.value = { key: 'Key is required' }
    return
  }

  if (insufficient.value) {
    formError.value = `Insufficient balance: this costs ${cost.value} credits but you have ${balance.value}.`
    return
  }

  loading.value = true
  try {
    const payload: Record<string, unknown> = {
      username: form.username.trim(),
      password: form.password,
      key: form.key.trim(),
      role: form.role,
      days: toInt(form.days),
      max_reset: toInt(form.max_reset),
      max_devices: toInt(form.max_devices),
    }
    if (form.role === 'reseller') payload.balance = toInt(form.balance)

    const res = await api.post<{ user: User; cost: number }>('/users', payload)
    created.value = {
      username: res.user.username,
      password: form.password,
      key: form.key.trim(),
      role: res.user.role,
      expires: res.user.expires_at
        ? new Date(res.user.expires_at).toLocaleDateString(undefined, { year: 'numeric', month: 'short', day: 'numeric' })
        : '-',
      days: toInt(form.days),
      max_devices: res.user.max_devices,
      max_reset: res.user.max_reset,
      balance: res.user.role === 'reseller' ? res.user.balance : null,
    }
    success.value = `User "${res.user.username}" created.` + (res.cost ? ` ${res.cost} credits deducted.` : '')
    Object.assign(form, blank())
    await auth.fetchMe() // refresh reseller balance
  } catch (e) {
    if (e instanceof ApiClientError) {
      formError.value = e.message
      if (e.code === 'validation_failed' && e.details) {
        fieldErrors.value = Object.fromEntries(
          Object.entries(e.details).map(([k, v]) => [k, `${k.replace('_', ' ')} ${String(v)}`.replace(/^./, (c) => c.toUpperCase())]),
        )
        formError.value = ''
      }
    } else {
      formError.value = 'Something went wrong'
    }
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="mx-auto max-w-2xl">
    <form class="card space-y-5 p-4 sm:p-5" novalidate @submit.prevent="submit">
      <div class="grid gap-4 sm:grid-cols-2">
        <div>
          <label for="username" class="field-label">Username</label>
          <input id="username" v-model="form.username" class="input" type="text" autocomplete="off" autocapitalize="none" />
          <p v-if="fieldErrors.username" class="mt-1 text-xs text-rose-600 dark:text-rose-400">{{ fieldErrors.username }}</p>
        </div>
        <div>
          <label for="password" class="field-label">Password</label>
          <input id="password" v-model="form.password" class="input" type="password" autocomplete="new-password" />
          <p v-if="fieldErrors.password" class="mt-1 text-xs text-rose-600 dark:text-rose-400">{{ fieldErrors.password }}</p>
        </div>
      </div>

      <div>
        <label for="key" class="field-label">Key <span class="font-normal text-rose-600 dark:text-rose-400">*</span></label>
        <div class="relative">
          <input id="key" v-model="form.key" class="input pr-24 font-mono" type="text" required aria-required="true" autocomplete="off" autocapitalize="none" spellcheck="false" />
          <button
            type="button"
            class="absolute inset-y-1 right-1 rounded-md bg-neutral-100 px-3 text-xs font-semibold text-neutral-700 transition hover:bg-neutral-200 dark:bg-neutral-800 dark:text-neutral-200 dark:hover:bg-neutral-700"
            @click="generateKey"
          >
            Generate
          </button>
        </div>
        <p v-if="fieldErrors.key" class="mt-1 text-xs text-rose-600 dark:text-rose-400">{{ fieldErrors.key }}</p>
      </div>

      <div class="grid gap-4 sm:grid-cols-2">
        <div>
          <label for="register" class="field-label">Register date</label>
          <input id="register" class="input opacity-70" type="text" :value="registerDate" disabled />
        </div>
        <div>
          <label for="days" class="field-label">Days</label>
          <input id="days" v-model="form.days" class="input" type="number" inputmode="numeric" min="1" max="3650" />
          <p class="mt-1 text-xs text-neutral-500 dark:text-neutral-400">Expires on <span class="font-medium">{{ expireDate }}</span></p>
          <p v-if="fieldErrors.days" class="mt-1 text-xs text-rose-600 dark:text-rose-400">{{ fieldErrors.days }}</p>
        </div>
      </div>

      <div class="grid gap-4 sm:grid-cols-2">
        <div>
          <label for="seller" class="field-label">Seller</label>
          <input id="seller" class="input opacity-70" type="text" :value="auth.user?.username" disabled />
        </div>
        <div>
          <label for="role" class="field-label">Role</label>
          <select id="role" v-model="form.role" class="input capitalize">
            <option v-for="r in roleOptions" :key="r" :value="r">{{ r }}</option>
          </select>
          <p v-if="fieldErrors.role" class="mt-1 text-xs text-rose-600 dark:text-rose-400">{{ fieldErrors.role }}</p>
        </div>
      </div>

      <div v-if="form.role === 'reseller'">
        <label for="balance" class="field-label">Balance</label>
        <input id="balance" v-model="form.balance" class="input" type="number" inputmode="numeric" min="0" />
        <p class="mt-1 text-xs text-neutral-500 dark:text-neutral-400">Initial credits for this reseller</p>
        <p v-if="fieldErrors.balance" class="mt-1 text-xs text-rose-600 dark:text-rose-400">{{ fieldErrors.balance }}</p>
      </div>

      <div class="grid gap-4 sm:grid-cols-2">
        <div>
          <label for="max_reset" class="field-label">Max Reset</label>
          <input id="max_reset" v-model="form.max_reset" class="input" type="number" inputmode="numeric" min="0" />
          <p v-if="fieldErrors.max_reset" class="mt-1 text-xs text-rose-600 dark:text-rose-400">{{ fieldErrors.max_reset }}</p>
        </div>
        <div>
          <label for="max_devices" class="field-label">Device</label>
          <input id="max_devices" v-model="form.max_devices" class="input" type="number" inputmode="numeric" min="1" />
          <p v-if="fieldErrors.max_devices" class="mt-1 text-xs text-rose-600 dark:text-rose-400">{{ fieldErrors.max_devices }}</p>
        </div>
      </div>

      <div
        v-if="isReseller"
        class="rounded-lg px-3 py-2 text-sm"
        :class="insufficient
          ? 'bg-rose-50 text-rose-700 dark:bg-rose-500/10 dark:text-rose-300'
          : 'bg-neutral-100 text-neutral-700 dark:bg-neutral-800 dark:text-neutral-300'"
      >
        Cost: <span class="font-semibold">{{ cost }}</span> credits (days × devices) · Your balance:
        <span class="font-semibold">{{ balance }}</span>
        <span v-if="insufficient"> · Not enough balance</span>
      </div>

      <p v-if="formError" class="rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-700 dark:bg-rose-500/10 dark:text-rose-300" role="alert">
        {{ formError }}
      </p>
      <p v-if="success" class="rounded-lg bg-emerald-50 px-3 py-2 text-sm text-emerald-700 dark:bg-emerald-500/10 dark:text-emerald-300" role="status">
        {{ success }}
      </p>

      <button type="submit" class="btn-primary w-full sm:w-auto" :disabled="loading || insufficient">
        {{ loading ? 'Creating…' : 'Create user' }}
      </button>
    </form>

    <!-- Credentials dialog -->
    <Modal v-if="created" title="User created" @close="created = null">
      <p class="text-sm text-neutral-500 dark:text-neutral-400">Copy these details and send them to the user. The password is not shown again after you close this.</p>
      <dl class="mt-3 divide-y divide-neutral-100 rounded-lg border border-neutral-200 text-sm dark:divide-neutral-800 dark:border-neutral-800">
        <div class="flex items-center justify-between gap-3 px-3 py-2">
          <dt class="text-neutral-500 dark:text-neutral-400">Username</dt>
          <dd class="min-w-0 break-all text-right font-mono font-medium">{{ created.username }}</dd>
        </div>
        <div class="flex items-center justify-between gap-3 px-3 py-2">
          <dt class="text-neutral-500 dark:text-neutral-400">Password</dt>
          <dd class="min-w-0 break-all text-right font-mono font-medium">{{ created.password }}</dd>
        </div>
        <div class="flex items-center justify-between gap-3 px-3 py-2">
          <dt class="text-neutral-500 dark:text-neutral-400">Key</dt>
          <dd class="min-w-0 break-all text-right font-mono font-medium">{{ created.key || '—' }}</dd>
        </div>
        <div class="flex items-center justify-between gap-3 px-3 py-2">
          <dt class="text-neutral-500 dark:text-neutral-400">Role</dt>
          <dd class="font-medium capitalize">{{ created.role }}</dd>
        </div>
        <div class="flex items-center justify-between gap-3 px-3 py-2">
          <dt class="text-neutral-500 dark:text-neutral-400">Expires</dt>
          <dd class="font-medium">{{ created.expires }} <span class="text-xs text-neutral-400">({{ created.days }}d)</span></dd>
        </div>
        <div class="flex items-center justify-between gap-3 px-3 py-2">
          <dt class="text-neutral-500 dark:text-neutral-400">Devices</dt>
          <dd class="font-medium tabular-nums">{{ created.max_devices }}</dd>
        </div>
        <div class="flex items-center justify-between gap-3 px-3 py-2">
          <dt class="text-neutral-500 dark:text-neutral-400">Max resets</dt>
          <dd class="font-medium tabular-nums">{{ created.max_reset }}</dd>
        </div>
        <div v-if="created.balance !== null" class="flex items-center justify-between gap-3 px-3 py-2">
          <dt class="text-neutral-500 dark:text-neutral-400">Balance</dt>
          <dd class="font-medium tabular-nums">{{ created.balance }}</dd>
        </div>
      </dl>
      <p v-if="copied === 'failed'" class="mt-3 text-xs text-rose-600 dark:text-rose-400" role="alert">Could not copy automatically. Select the text and copy it manually.</p>
      <div class="mt-4 flex justify-end gap-2">
        <button type="button" class="btn-ghost" @click="created = null">Done</button>
        <button type="submit" class="btn-primary" @click="copyText(createdText, 'all')">
          {{ copied === 'all' ? 'Copied ✓' : 'Copy all' }}
        </button>
      </div>
    </Modal>
  </div>
</template>
