<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ApiClientError } from '@/api/client'
import { useAuthStore } from '@/stores/auth'
import ThemeToggle from '@/components/ThemeToggle.vue'

const auth = useAuthStore()
const router = useRouter()

const mode = ref<'credentials' | 'key'>('credentials')
const username = ref('')
const password = ref('')
const key = ref('')
const loading = ref(false)
const error = ref('')

const canSubmit = computed(() =>
  mode.value === 'credentials'
    ? username.value.trim() !== '' && password.value !== ''
    : key.value.trim() !== '',
)

function setMode(m: 'credentials' | 'key') {
  mode.value = m
  error.value = ''
}

async function submit() {
  if (!canSubmit.value || loading.value) return
  loading.value = true
  error.value = ''
  try {
    if (mode.value === 'credentials') {
      await auth.login({ username: username.value.trim(), password: password.value })
    } else {
      await auth.login({ key: key.value.trim() })
    }
    router.push({ name: 'dashboard' })
  } catch (e) {
    error.value = e instanceof ApiClientError ? e.message : 'Something went wrong'
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="relative flex min-h-full items-center justify-center px-3 py-8">
    <div class="absolute right-4 top-4"><ThemeToggle /></div>

    <div class="w-full max-w-sm">
      <div class="mb-6 flex flex-col items-center">
        <img src="/logo.png" alt="Aurum" class="h-14 w-14 object-contain" />
        <h1 class="mt-3 text-xl font-semibold tracking-tight">Sign in</h1>
        <p class="text-[13px] text-neutral-500 dark:text-neutral-400">to continue to Aurum</p>
      </div>

      <div class="card p-5 sm:p-6">
        <div class="mb-4 grid grid-cols-2 gap-0.5 rounded-md bg-neutral-100 p-0.5 dark:bg-neutral-800" role="tablist">
          <button
            type="button"
            role="tab"
            :aria-selected="mode === 'credentials'"
            class="h-7 rounded text-[13px] font-medium transition-colors"
            :class="mode === 'credentials' ? 'bg-white shadow-card dark:bg-neutral-900' : 'text-neutral-500 dark:text-neutral-400'"
            @click="setMode('credentials')"
          >
            Username
          </button>
          <button
            type="button"
            role="tab"
            :aria-selected="mode === 'key'"
            class="h-7 rounded text-[13px] font-medium transition-colors"
            :class="mode === 'key' ? 'bg-white shadow-card dark:bg-neutral-900' : 'text-neutral-500 dark:text-neutral-400'"
            @click="setMode('key')"
          >
            Key
          </button>
        </div>

        <form class="space-y-3" @submit.prevent="submit">
          <template v-if="mode === 'credentials'">
            <div>
              <label for="username" class="field-label">Username</label>
              <input id="username" v-model="username" class="input" type="text" autocomplete="username" autocapitalize="none" required />
            </div>
            <div>
              <label for="password" class="field-label">Password</label>
              <input id="password" v-model="password" class="input" type="password" autocomplete="current-password" required />
            </div>
          </template>
          <div v-else>
            <label for="key" class="field-label">License key</label>
            <input id="key" v-model="key" class="input font-mono" type="text" autocomplete="off" autocapitalize="none" spellcheck="false" required />
          </div>

          <p
            v-if="error"
            class="rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-700 dark:bg-rose-500/10 dark:text-rose-300"
            role="alert"
          >
            {{ error }}
          </p>

          <button type="submit" class="btn-primary w-full !h-9" :disabled="!canSubmit || loading">
            {{ loading ? 'Signing in…' : 'Sign in' }}
          </button>
        </form>
      </div>
    </div>
  </div>
</template>
