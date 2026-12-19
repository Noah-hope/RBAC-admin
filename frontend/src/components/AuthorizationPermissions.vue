<script setup lang="ts">
import { computed } from 'vue'
import type { PermissionGrant } from '../api/types'
const props = defineProps<{ permissions: PermissionGrant[]; roleNames?: Map<number, string> }>()
const groups = computed(() => {
  const apps = new Map<number, { id: number; name: string; permissions: PermissionGrant[] }>()
  for (const p of props.permissions) {
    if (!apps.has(p.applicationId))
      apps.set(p.applicationId, { id: p.applicationId, name: p.applicationName, permissions: [] })
    apps.get(p.applicationId)!.permissions.push(p)
  }
  return [...apps.values()]
})
function rolePath(source: PermissionGrant['sources'][number]) {
  return source.rolePath
    .map((id) => (id === source.roleId ? source.roleName : (props.roleNames?.get(id) ?? '#' + id)))
    .join(' → ')
}
</script>
<template>
  <section v-for="app in groups" :key="app.id" class="grant-group">
    <h3>
      {{ app.name }}
      <span class="count">{{ app.permissions.length }}</span>
    </h3>
    <article v-for="p in app.permissions" :key="p.permissionId" class="grant-row">
      <div>
        <strong>{{ p.name }}</strong>
        <span v-if="!p.effective" class="status-pill inactive">未生效</span>
        <code class="cell-subtitle">{{ p.code }}</code>
      </div>
      <div>
        <div v-for="source in p.sources" :key="source.rolePath.join('/')" class="grant-source">
          <span class="status-pill" :class="source.rolePath.length > 1 ? 'inherited' : 'positive'">
            {{ source.rolePath.length > 1 ? '继承' : '直接' }}
          </span>
          {{ rolePath(source) }}
        </div>
        <details v-if="p.apis.length">
          <summary>关联接口（{{ p.apis.length }}）</summary>
          <div v-for="a in p.apis" :key="a.operationId" class="authorization-endpoint">
            <span class="status-pill http-method">{{ a.httpMethod }}</span>
            <code>{{ a.path }}</code>
            <small>{{ a.operationId }}</small>
          </div>
        </details>
      </div>
    </article>
  </section>
  <p v-if="!groups.length" class="empty-note">暂无权限</p>
</template>
