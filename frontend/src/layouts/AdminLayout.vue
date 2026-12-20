<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Lock, Menu, ArrowRight } from '@element-plus/icons-vue'
import { navigation } from '../router'
import { useSession } from '../stores/session'
import { useTask } from '../composables/useTask'
import TaskError from '../components/TaskError.vue'
import BrandMark from '../components/BrandMark.vue'
const route = useRoute(),
  router = useRouter(),
  session = useSession()
const icons = { Lock, Menu, ArrowRight }
const mobileNav = ref(false)
const { busy, error, run } = useTask()
const items = computed(() =>
  navigation.map((item) => ({ ...item, locked: !session.has(item.permission) })),
)
const current = computed(() => items.value.find((item) => item.path === route.matched.at(-1)?.path))
const returnPage = computed(() => {
  const accessible = items.value.filter((item) => !item.locked)
  return accessible.find((item) => item.path === '/me') ?? accessible[0]
})
async function logout() {
  await run(async () => {
    await session.logout()
    await router.replace('/login')
  })
}
</script>
<template>
  <div class="admin-shell">
    <svg class="nav-symbols" aria-hidden="true">
      <symbol id="rbac-nav-shield" viewBox="0 0 24 24">
        <path d="M12 3 21 7v5c0 4.8-4.4 8.2-9 9.5C7.4 20.2 3 16.8 3 12V7l9-4Z" />
        <path d="m8 12 2.5 2.5L16 9" />
      </symbol>
      <symbol id="rbac-nav-layers" viewBox="0 0 24 24">
        <path d="m12 3 9 5-9 5-9-5 9-5ZM3 12l9 5 9-5M3 16l9 5 9-5" />
      </symbol>
      <symbol id="rbac-nav-grid" viewBox="0 0 24 24">
        <rect x="4" y="4" width="6" height="6" rx="1" />
        <rect x="14" y="4" width="6" height="6" rx="1" />
        <rect x="4" y="14" width="6" height="6" rx="1" />
        <rect x="14" y="14" width="6" height="6" rx="1" />
      </symbol>
      <symbol id="rbac-nav-departments" viewBox="0 0 24 24">
        <rect x="9" y="3" width="6" height="5" rx="1" />
        <path d="M12 8v4M5 16v-4h14v4" />
        <rect x="2" y="16" width="6" height="5" rx="1" />
        <rect x="16" y="16" width="6" height="5" rx="1" />
      </symbol>
      <symbol id="rbac-nav-users" viewBox="0 0 24 24">
        <circle cx="9" cy="8" r="3" />
        <path d="M3 20v-2a4 4 0 0 1 4-4h4a4 4 0 0 1 4 4v2M16 5a3 3 0 0 1 0 6m2 3a4 4 0 0 1 3 4v2" />
      </symbol>
      <symbol id="rbac-nav-key" viewBox="0 0 24 24">
        <circle cx="8" cy="10" r="4" />
        <path d="m11 13 7 7 3-3-2-2-2 2-2-2 2-2" />
      </symbol>
    </svg>
    <aside class="sidebar" :class="{ 'is-open': mobileNav }">
      <RouterLink :to="returnPage?.path ?? '/me'" class="brand">
        <BrandMark />
        <div>
          <strong>权限管理系统</strong>
        </div>
      </RouterLink>
      <nav aria-label="主导航">
        <span class="nav-label">权限配置</span>
        <template v-for="item in items" :key="item.path">
          <span v-if="item.path === '/me'" class="nav-label">个人中心</span>
          <RouterLink
            :to="item.path"
            class="nav-link"
            :title="item.locked ? '无权限' : undefined"
            @click="mobileNav = false"
          >
            <svg class="nav-icon" aria-hidden="true"><use :href="'#rbac-nav-' + item.icon" /></svg>
            <span>{{ item.title }}</span>
            <el-icon v-if="item.locked" class="nav-lock" aria-hidden="true"><icons.Lock /></el-icon>
          </RouterLink>
        </template>
      </nav>
    </aside>
    <button v-if="mobileNav" class="nav-scrim" aria-label="关闭导航" @click="mobileNav = false" />
    <div class="workspace">
      <header class="topbar">
        <div class="breadcrumb">
          <el-button
            text
            class="mobile-toggle"
            aria-label="打开导航"
            @click="mobileNav = !mobileNav"
          >
            <el-icon><icons.Menu /></el-icon>
          </el-button>
          <span>权限管理系统</span>
          <el-icon><icons.ArrowRight /></el-icon>
          <strong>{{ current?.title ?? '权限中心' }}</strong>
        </div>
        <div class="top-identity">
          <span class="avatar" aria-hidden="true">{{ session.user?.name.slice(0, 1) }}</span>
          <strong :title="session.user?.no">{{ session.user?.name }}</strong>
          <el-button :loading="busy" @click="logout">退出登录</el-button>
        </div>
      </header>
      <main class="content" id="main-content">
        <TaskError :message="error" />
        <RouterView v-if="current && !current.locked" :key="route.path" />
        <section v-else class="denied-panel">
          <span class="denied-mark">
            <el-icon><icons.Lock /></el-icon>
          </span>
          <h1>暂时无法访问</h1>
          <p>当前账号暂时无法使用「{{ current?.title }}」。请联系管理员。</p>
          <div v-if="returnPage" class="inline-actions">
            <el-button @click="router.push(returnPage.path)">
              {{ returnPage.path === '/me' ? '返回' : '进入' }}{{ returnPage.title }}
            </el-button>
          </div>
        </section>
      </main>
    </div>
  </div>
</template>
