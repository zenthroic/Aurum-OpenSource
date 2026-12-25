<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { api, ApiClientError } from '@/api/client'
import type { ManagedUser, UsersPage } from '@/api/types'
import { useAuthStore } from '@/stores/auth'
import Modal from '@/components/Modal.vue'

const auth = useAuthStore()

const filters = reactive({ search: '', role: '', status: '', page: 1 })
const data = ref<UsersPage | null>(null)
const loading = ref(true)
const error = ref('')
const notice = ref('')

const roleFilters = computed(() =>
  auth.role === 'owner' ? ['admin', 'reseller', 'member'] : auth.role === 'admin' ? ['reseller', 'member'] : ['member'],
)
const showSeller = computed(() => auth.role !== 'reseller')

let reqId = 0
async function load() {
  const my = ++reqId
  loading.value = true
  error.value = ''
  try {
    const q = new URLSearchParams({ page: String(filters.page) })
    if (filters.search.trim()) q.set('search', filters.search.trim())
    if (filters.role) q.set('role', filters.role)
    if (filters.status) q.set('status', filters.status)
    const res = await api.get<UsersPage>(`/users?${q}`)
    if (my !== reqId) return
    data.value = res
    filters.page = res.page
  } catch (e) {
    if (my !== reqId) return
    error.value = e instanceof ApiClientError ? e.message : 'Failed to load users'
  } finally {
    if (my === reqId) loading.value = false
  }
}

let timer: ReturnType<typeof setTimeout> | undefined
watch(
  () => filters.search,
  () => {
    clearTimeout(timer)
    timer = setTimeout(() => {
      filters.page = 1
      load()
    }, 300)
  },
)
watch(
  () => [filters.role, filters.status],
  () => {
    filters.page = 1
    load()
  },
)
function go(page: number) {
  filters.page = page
  load()
}
onMounted(load)
onBeforeUnmount(() => clearTimeout(timer))

// ---- actions ---------------------------------------------------------------

type ActionKind = 'ban' | 'unban' | 'delete' | 'reset' | 'renew' | 'balance'
const action = ref<{ kind: ActionKind; user: ManagedUser } | null>(null)
const amount = ref('')
const busy = ref(false)
const modalError = ref('')

function open(kind: ActionKind, user: ManagedUser) {
  action.value = { kind, user }
  amount.value = ''
  modalError.value = ''
}
function close() {
  if (!busy.value) action.value = null
}

const renewCost = computed(() => {
  if (auth.role !== 'reseller' || !action.value) return null
  const d = /^\d+$/.test(amount.value) ? parseInt(amount.value, 10) : 0
  return d * action.value.user.max_devices
})

const titles: Record<ActionKind, string> = {
  ban: 'Ban user',
  unban: 'Unban user',
  delete: 'Delete user',
  reset: 'Reset devices',
  renew: 'Add days / Renew',
  balance: 'Add balance',
}

async function confirm() {
  if (!action.value || busy.value) return
  const { kind, user } = action.value
  busy.value = true
  modalError.value = ''
  try {
    const n = /^\d+$/.test(amount.value) ? parseInt(amount.value, 10) : NaN
    let msg = ''
    if (kind === 'ban') {
      await api.post(`/users/${user.id}/ban`)
      msg = `${user.username} banned.`
    } else if (kind === 'unban') {
      await api.post(`/users/${user.id}/unban`)
      msg = `${user.username} unbanned.`
    } else if (kind === 'delete') {
      await api.delete(`/users/${user.id}`)
      msg = `${user.username} deleted.`
    } else if (kind === 'reset') {
      await api.post(`/users/${user.id}/reset-device`)
      msg = `Devices cleared for ${user.username}.`
    } else if (kind === 'renew') {
      const res = await api.post<{ cost: number }>(`/users/${user.id}/renew`, { days: n })
      msg = `${user.username} renewed by ${n} days.` + (res.cost ? ` ${res.cost} credits deducted.` : '')
    } else {
      await api.post(`/users/${user.id}/add-balance`, { amount: n })
      msg = `Added ${n} credits to ${user.username}.`
    }
    action.value = null
    notice.value = msg
    if (kind === 'renew' && auth.role === 'reseller') await auth.fetchMe()
    await load()
  } catch (e) {
    if (e instanceof ApiClientError) {
      const first = e.details ? Object.values(e.details)[0] : null
      modalError.value = first ? `${e.message}: ${String(first)}` : e.message
    } else {
      modalError.value = 'Something went wrong'
    }
  } finally {
    busy.value = false
  }
}

// ---- display ---------------------------------------------------------------

function fmtDate(iso: string | null) {
  if (!iso) return '—'
  return new Date(iso).toLocaleDateString(undefined, { year: 'numeric', month: 'short', day: 'numeric' })
}
function statusOf(u: ManagedUser) {
  if (u.status === 'banned') return { label: 'Banned', cls: 'bg-rose-100 text-rose-700 dark:bg-rose-500/15 dark:text-rose-300' }
  if (u.expired) return { label: 'Expired', cls: 'bg-amber-100 text-amber-700 dark:bg-amber-500/15 dark:text-amber-300' }
  return { label: 'Active', cls: 'bg-emerald-100 text-emerald-700 dark:bg-emerald-500/15 dark:text-emerald-300' }
}
const link =
  'rounded-md px-2 py-1 text-xs font-medium text-neutral-600 transition hover:bg-neutral-100 dark:text-neutral-300 dark:hover:bg-neutral-800'
</script>

<template>
  <div class="space-y-4">
    <!-- Filters -->
    <div class="card flex flex-col gap-3 p-4 sm:flex-row">
      <input v-model="filters.search" class="input sm:flex-1" type="search" placeholder="Search username…" aria-label="Search username" />
      <select v-model="filters.role" class="input capitalize sm:w-40" aria-label="Filter by role">
        <option value="">All roles</option>
        <option v-for="r in roleFilters" :key="r" :value="r">{{ r }}</option>
      </select>
      <select v-model="filters.status" class="input sm:w-40" aria-label="Filter by status">
        <option value="">All statuses</option>
        <option value="active">Active</option>
        <option value="banned">Banned</option>
        <option value="expired">Expired</option>
      </select>
    </div>

    <p v-if="notice" class="rounded-lg bg-emerald-50 px-3 py-2 text-sm text-emerald-700 dark:bg-emerald-500/10 dark:text-emerald-300" role="status">
      {{ notice }}
    </p>

    <div v-if="error" class="card p-6 text-center">
      <p class="text-sm text-rose-600 dark:text-rose-400">{{ error }}</p>
      <button type="button" class="btn-primary mt-4" @click="load">Retry</button>
    </div>

    <div v-else class="card overflow-hidden">
      <div class="overflow-x-auto">
        <table class="w-full min-w-[56rem] text-left text-sm">
          <thead class="border-b border-neutral-200 bg-neutral-50 text-xs text-neutral-500 dark:border-neutral-800 dark:bg-neutral-900 dark:text-neutral-400">
            <tr>
              <th class="px-3 py-2 font-medium">Username</th>
              <th class="px-3 py-2 font-medium">Role</th>
              <th class="px-3 py-2 font-medium">Status</th>
              <th v-if="showSeller" class="px-3 py-2 font-medium">Seller</th>
              <th class="px-3 py-2 font-medium">Expiry</th>
              <th class="px-3 py-2 font-medium">Devices</th>
              <th class="px-3 py-2 font-medium">Resets</th>
              <th class="px-3 py-2 font-medium">Balance</th>
              <th class="px-3 py-2 font-medium">Actions</th>
            </tr>
          </thead>
          <tbody class="divide-y divide-neutral-100 dark:divide-neutral-800">
            <tr v-if="loading && !data">
              <td :colspan="showSeller ? 9 : 8" class="px-3 py-8 text-center text-neutral-400">Loading…</td>
            </tr>
            <tr v-else-if="data && data.users.length === 0">
              <td :colspan="showSeller ? 9 : 8" class="px-3 py-8 text-center text-neutral-400">No users found</td>
            </tr>
            <tr v-for="u in data?.users" :key="u.id" :class="loading ? 'opacity-60' : ''">
              <td class="px-3 py-2 font-medium">{{ u.username }}</td>
              <td class="px-3 py-2 capitalize">{{ u.role }}</td>
              <td class="px-3 py-2">
                <span class="rounded-full px-2 py-0.5 text-xs font-medium" :class="statusOf(u).cls">{{ statusOf(u).label }}</span>
              </td>
              <td v-if="showSeller" class="px-3 py-2 text-neutral-500 dark:text-neutral-400">{{ u.seller ?? '—' }}</td>
              <td class="px-3 py-2 whitespace-nowrap">
                {{ fmtDate(u.expires_at) }}
                <span v-if="u.days_remaining !== null && !u.expired" class="text-xs text-neutral-400">({{ u.days_remaining }}d)</span>
              </td>
              <td class="px-3 py-2 tabular-nums">{{ u.devices_used }}/{{ u.max_devices }}</td>
              <td class="px-3 py-2 tabular-nums">{{ u.reset_used }}/{{ u.max_reset }}</td>
              <td class="px-3 py-2 tabular-nums">{{ u.balance ?? '—' }}</td>
              <td class="px-3 py-2">
                <div class="flex flex-wrap gap-1">
                  <button v-if="u.status === 'active'" type="button" :class="link" @click="open('ban', u)">Ban</button>
                  <button v-else type="button" :class="link" @click="open('unban', u)">Unban</button>
                  <button type="button" :class="link" @click="open('renew', u)">Renew</button>
                  <button type="button" :class="link" @click="open('reset', u)">Reset device</button>
                  <button v-if="u.can_add_balance" type="button" :class="link" @click="open('balance', u)">Add balance</button>
                  <button type="button" :class="[link, '!text-rose-600 dark:!text-rose-400']" @click="open('delete', u)">Delete</button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <div v-if="data" class="flex items-center justify-between border-t border-neutral-200 px-3 py-2 text-sm dark:border-neutral-800">
        <span class="text-neutral-500 dark:text-neutral-400">{{ data.total }} user{{ data.total === 1 ? '' : 's' }} · Page {{ data.page }} of {{ data.total_pages }}</span>
        <div class="flex gap-2">
          <button type="button" class="btn-ghost" :disabled="data.page <= 1 || loading" @click="go(data.page - 1)">Previous</button>
          <button type="button" class="btn-ghost" :disabled="data.page >= data.total_pages || loading" @click="go(data.page + 1)">Next</button>
        </div>
      </div>
    </div>

    <!-- Action modal -->
    <Modal v-if="action" :title="titles[action.kind]" @close="close">
      <form class="space-y-4" @submit.prevent="confirm">
        <p v-if="action.kind === 'ban'" class="text-sm text-neutral-600 dark:text-neutral-300">
          Ban <b>{{ action.user.username }}</b>? They will not be able to log in. Credits are not refunded.
        </p>
        <p v-else-if="action.kind === 'unban'" class="text-sm text-neutral-600 dark:text-neutral-300">
          Unban <b>{{ action.user.username }}</b>?
        </p>
        <p v-else-if="action.kind === 'delete'" class="text-sm text-neutral-600 dark:text-neutral-300">
          Delete <b>{{ action.user.username }}</b> permanently? This cannot be undone and credits are not refunded.
        </p>
        <p v-else-if="action.kind === 'reset'" class="text-sm text-neutral-600 dark:text-neutral-300">
          Clear all device bindings for <b>{{ action.user.username }}</b>? Their reset count is not changed.
        </p>
        <div v-else-if="action.kind === 'renew'">
          <label for="amt" class="field-label">Days to add for {{ action.user.username }}</label>
          <input id="amt" v-model="amount" class="input" type="number" inputmode="numeric" min="1" max="3650" autofocus />
          <p v-if="renewCost !== null" class="mt-1 text-xs text-neutral-500 dark:text-neutral-400">
            Cost: {{ renewCost }} credits (days × {{ action.user.max_devices }} device{{ action.user.max_devices === 1 ? '' : 's' }}) · Your balance: {{ auth.user?.balance ?? 0 }}
          </p>
        </div>
        <div v-else>
          <label for="amt" class="field-label">Credits to add to {{ action.user.username }}</label>
          <input id="amt" v-model="amount" class="input" type="number" inputmode="numeric" min="1" autofocus />
          <p class="mt-1 text-xs text-neutral-500 dark:text-neutral-400">Current balance: {{ action.user.balance ?? 0 }}</p>
        </div>

        <p v-if="modalError" class="rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-700 dark:bg-rose-500/10 dark:text-rose-300" role="alert">{{ modalError }}</p>

        <div class="flex justify-end gap-2">
          <button type="button" class="btn-ghost" :disabled="busy" @click="close">Cancel</button>
          <button
            type="submit"
            class="btn-primary"
            :class="action.kind === 'delete' || action.kind === 'ban' ? '!bg-rose-600 hover:!bg-rose-700' : ''"
            :disabled="busy || ((action.kind === 'renew' || action.kind === 'balance') && !/^[1-9]\d*$/.test(amount))"
          >
            {{ busy ? 'Working…' : 'Confirm' }}
          </button>
        </div>
      </form>
    </Modal>
  </div>
</template>
