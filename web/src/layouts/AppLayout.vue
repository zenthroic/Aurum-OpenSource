<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { RouterLink, RouterView, useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { navForRole } from '@/nav'
import Icon from '@/components/Icon.vue'
import ThemeToggle from '@/components/ThemeToggle.vue'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()

const open = ref(false)
const menuOpen = ref(false)
const items = computed(() => navForRole(auth.role))
const avatarSrc = computed(() => (auth.user?.avatar ? `/api/profile/avatar?v=${auth.user.avatar}` : ''))
const initial = computed(() => (auth.user?.username ?? '?').charAt(0).toUpperCase())

watch(
  () => route.fullPath,
  () => {
    open.value = false
    menuOpen.value = false
  },
)

async function logout() {
  menuOpen.value = false
  await auth.logout()
  router.push({ name: 'login' })
}
</script>

<template>
  <a href="#main" class="sr-only focus:not-sr-only focus:absolute focus:left-2 focus:top-2 focus:z-50 focus:rounded-md focus:bg-white focus:px-3 focus:py-1.5 focus:text-sm focus:shadow-pop dark:focus:bg-neutral-800">Skip to content</a>
  <div class="flex h-full">
    <!-- Mobile overlay -->
    <div
      v-if="open"
      class="fixed inset-0 z-30 bg-black/40 lg:hidden"
      @click="open = false"
    />

    <!-- Sidebar -->
    <aside
      class="fixed inset-y-0 left-0 z-40 flex w-64 flex-col border-r border-neutral-200 bg-white transition-transform dark:border-neutral-800 dark:bg-neutral-900 lg:static lg:translate-x-0"
      :class="open ? 'translate-x-0' : '-translate-x-full'"
    >
      <div class="flex h-12 items-center justify-between px-4">
        <div class="flex items-center gap-2">
          <img src="/logo.png" alt="Aurum" class="h-7 w-7 shrink-0 object-contain" />
          <span class="text-[15px] font-semibold tracking-tight">Aurum</span>
        </div>
        <button type="button" class="btn-ghost !px-2 lg:hidden" aria-label="Close menu" @click="open = false">
          <Icon name="x" />
        </button>
      </div>

      <nav class="flex-1 space-y-0.5 overflow-y-auto px-2 py-1">
        <RouterLink
          v-for="item in items"
          :key="item.to"
          :to="item.to"
          class="relative flex h-8 items-center gap-2.5 rounded-md px-2.5 text-[13px] font-medium text-neutral-600 transition-colors hover:bg-neutral-100 dark:text-neutral-300 dark:hover:bg-neutral-800"
          active-class="nav-active !bg-brand-50 !text-brand-700 dark:!bg-brand-600/15 dark:!text-brand-500"
        >
          <Icon :name="item.icon" />
          <span class="truncate">{{ item.label }}</span>
        </RouterLink>
      </nav>

      <div class="border-t border-neutral-200 p-2 dark:border-neutral-700/70">
        <div class="mb-1 flex items-center gap-2.5 px-2 py-1">
          <span class="flex h-7 w-7 shrink-0 items-center justify-center overflow-hidden rounded-full bg-brand-100 text-xs font-semibold text-brand-700 dark:bg-brand-600/25 dark:text-brand-100">
            <img v-if="avatarSrc" :src="avatarSrc" alt="" class="h-full w-full object-cover" />
            <template v-else>{{ initial }}</template>
          </span>
          <div class="min-w-0 leading-tight">
            <p class="truncate text-[13px] font-semibold">{{ auth.user?.username }}</p>
            <p class="text-[11px] capitalize text-neutral-500 dark:text-neutral-400">{{ auth.user?.role }}</p>
          </div>
        </div>
        <button type="button" class="btn-ghost w-full !justify-start !px-2.5" @click="logout">
          <Icon name="logout" />
          Sign out
        </button>
      </div>
    </aside>

    <!-- Main -->
    <div class="flex min-w-0 flex-1 flex-col">
      <header
        class="sticky top-0 z-20 flex h-12 items-center gap-2 border-b border-neutral-200 bg-white/85 px-3 backdrop-blur dark:border-neutral-700/70 dark:bg-neutral-900/85 sm:px-5"
      >
        <button type="button" class="btn-ghost !px-2 lg:hidden" aria-label="Open menu" @click="open = true">
          <Icon name="menu" />
        </button>
        <h1 class="flex-1 truncate text-[15px] font-semibold">{{ route.meta.title }}</h1>
        <div class="profile-menu" @keydown.esc="menuOpen = false">
          <div v-if="menuOpen" class="profile-menu-backdrop" @click="menuOpen = false" />
          <button
            type="button"
            class="profile-chip"
            :class="{ 'profile-chip-active': menuOpen || route.path === '/profile' }"
            aria-haspopup="menu"
            :aria-expanded="menuOpen"
            :aria-label="`Account menu: ${auth.user?.username ?? ''}`"
            @click="menuOpen = !menuOpen"
          >
            <span class="avatar overflow-hidden">
              <img v-if="avatarSrc" :src="avatarSrc" alt="" class="h-full w-full object-cover" />
              <template v-else>{{ initial }}</template>
            </span>
            <span class="hidden min-w-0 text-left leading-tight sm:block">
              <span class="block max-w-[9rem] truncate text-[13px] font-semibold">{{ auth.user?.username }}</span>
              <span class="block text-[11px] capitalize text-neutral-500 dark:text-neutral-400">{{ auth.user?.role }}</span>
            </span>
          </button>
          <div v-if="menuOpen" class="profile-menu-panel" role="menu">
            <RouterLink to="/profile" class="profile-menu-item" role="menuitem" @click="menuOpen = false">
              <Icon name="user" />
              Profile
            </RouterLink>
            <button type="button" class="profile-menu-item" role="menuitem" @click="logout">
              <Icon name="logout" />
              Sign out
            </button>
          </div>
        </div>
        <ThemeToggle />
      </header>

      <main id="main" class="flex-1 overflow-y-auto p-3 sm:p-5">
        <div class="mx-auto w-full max-w-6xl">
          <RouterView />
        </div>
      </main>
    </div>
  </div>
</template>
