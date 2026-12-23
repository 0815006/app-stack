<template>
  <div class="layout-wrapper" :class="{ 'is-collapsed': sidebarCollapsed }">
    <aside class="layout-sidebar">
      <Sidebar v-model="sidebarCollapsed" />
    </aside>

    <header class="layout-header">
      <Header />
    </header>

    <main class="layout-main">
      <router-view />
    </main>

    <footer class="layout-footer">
      <StatusBar />
    </footer>
  </div>
</template>

<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import Header from './Header.vue'
import Sidebar from './Sidebar.vue'
import StatusBar from './StatusBar.vue'

const sidebarCollapsed = ref(false)
let compactMediaQuery: MediaQueryList | null = null

function handleViewportChange(event: MediaQueryListEvent) {
  if (event.matches) {
    sidebarCollapsed.value = true
  }
}

onMounted(() => {
  compactMediaQuery = window.matchMedia('(max-width: 900px)')
  sidebarCollapsed.value = compactMediaQuery.matches
  compactMediaQuery.addEventListener('change', handleViewportChange)
})

onUnmounted(() => {
  compactMediaQuery?.removeEventListener('change', handleViewportChange)
})
</script>

<style scoped>
.layout-wrapper {
  display: grid;
  grid-template-columns: 240px minmax(0, 1fr);
  grid-template-rows: 64px minmax(0, 1fr) 34px;
  width: 100%;
  height: 100dvh;
  overflow: hidden;
  background: var(--color-background);
  transition: grid-template-columns 220ms ease;
}

.layout-wrapper.is-collapsed {
  grid-template-columns: 72px minmax(0, 1fr);
}

.layout-sidebar {
  grid-column: 1 / 2;
  grid-row: 1 / 4;
  min-width: 0;
  overflow: hidden;
  background: var(--color-primary);
}

.layout-header {
  grid-column: 2 / 3;
  grid-row: 1 / 2;
  min-width: 0;
  background: var(--color-card);
  border-bottom: 1px solid var(--color-border);
  z-index: 10;
}

.layout-main {
  grid-column: 2 / 3;
  grid-row: 2 / 3;
  min-width: 0;
  overflow-y: auto;
  padding: clamp(16px, 2.4vw, 32px);
}

.layout-footer {
  grid-column: 2 / 3;
  grid-row: 3 / 4;
  min-width: 0;
  background: var(--color-card);
  border-top: 1px solid var(--color-border);
}

@media (max-width: 640px) {
  .layout-wrapper,
  .layout-wrapper.is-collapsed {
    grid-template-columns: 64px minmax(0, 1fr);
    grid-template-rows: 56px minmax(0, 1fr) 34px;
  }

  .layout-main {
    padding: 12px;
  }
}
</style>
