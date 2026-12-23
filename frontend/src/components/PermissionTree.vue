<script setup lang="ts">
import { computed, ref, useId, watch } from 'vue'
import { ArrowRight, Search } from '@element-plus/icons-vue'
import type { Application, Permission } from '../api/types'

const props = defineProps<{
  catalog: (Application & { permissions: Permission[] })[]
  selectedIds: number[]
  action: string
  single?: boolean
  disabledId?: number
}>()
const emit = defineEmits<{ toggle: [id: number, checked: boolean] }>()
const radioGroup = useId()
const selectedApp = ref(
  props.catalog.find((item) => item.permissions.some((p) => p.id === props.selectedIds[0]))?.id,
)
const app = computed(
  () => props.catalog.find((item) => item.id === selectedApp.value) ?? props.catalog[0],
)
const keyword = ref('')
const query = computed(() => keyword.value.trim().toLowerCase())
const collapsed = ref(new Set<number>())
const typeNames = { MENU: '菜单', BUTTON: '按钮' }

const groups = computed(() => {
  const entries = app.value?.permissions ?? []
  const roots: Permission[] = []
  const byMenu = new Map<number, Permission[]>()
  for (const item of entries) {
    if (item.parentId === null) roots.push(item)
    else {
      const children = byMenu.get(item.parentId) ?? []
      children.push(item)
      byMenu.set(item.parentId, children)
    }
  }
  const matches = (permission: Permission) =>
    (permission.name + ' ' + permission.code).toLowerCase().includes(query.value)
  return roots.flatMap((root) => {
    const children = byMenu.get(root.id) ?? []
    if (matches(root)) return [{ root, children }]
    const matching = children.filter(matches)
    return matching.length ? [{ root, children: matching }] : []
  })
})

function chooseApplication(id: number) {
  selectedApp.value = id
  keyword.value = ''
  collapsed.value.clear()
}
function toggleGroup(id: number) {
  if (collapsed.value.has(id)) collapsed.value.delete(id)
  else collapsed.value.add(id)
}
watch(
  () => props.single,
  () => {
    keyword.value = ''
  },
)
</script>
<template>
  <div class="role-config-grid">
    <div class="inline-apps" role="group" aria-label="业务应用">
      <button
        v-for="item in catalog"
        :key="item.id"
        type="button"
        class="app-choice"
        :class="{ selected: app?.id === item.id }"
        :aria-label="item.name"
        :aria-pressed="app?.id === item.id"
        @click="chooseApplication(item.id)"
      >
        <span class="app-mark" aria-hidden="true">{{ item.name.slice(0, 1) }}</span>
        {{ item.name }}
      </button>
    </div>
    <div class="role-permission-tree">
      <div class="role-permission-filter">
        <label class="prototype-search">
          <el-icon><Search /></el-icon>
          <input
            v-model="keyword"
            @keydown.enter.prevent
            type="search"
            aria-label="搜索当前应用的权限"
            placeholder="搜索权限名称或标识"
          />
        </label>
      </div>
      <div :key="app?.id" class="permission-rows">
        <template v-for="group in groups" :key="group.root.id">
          <div
            v-for="permission in [
              group.root,
              ...(!collapsed.has(group.root.id) || query ? group.children : []),
            ]"
            :key="permission.id"
            class="role-permission-row"
            :class="{ 'is-child': permission.parentId !== null }"
          >
            <button
              v-if="permission.id === group.root.id && group.children.length && !query"
              type="button"
              class="menu-toggle"
              :aria-expanded="!collapsed.has(permission.id)"
              :aria-label="(collapsed.has(permission.id) ? '展开' : '收起') + permission.name"
              @click="toggleGroup(permission.id)"
            >
              <el-icon :class="{ expanded: !collapsed.has(permission.id) }">
                <ArrowRight />
              </el-icon>
            </button>
            <span v-else class="menu-toggle-spacer" />
            <div class="role-permission-value">
              <label>
                <input
                  :key="single ? 'single' : 'multiple'"
                  :type="single ? 'radio' : 'checkbox'"
                  :name="single ? radioGroup : undefined"
                  :aria-label="`${action} ${permission.name}`"
                  :value="permission.id"
                  :checked="selectedIds.includes(permission.id)"
                  :disabled="permission.id === disabledId"
                  @change="
                    emit('toggle', permission.id, ($event.target as HTMLInputElement).checked)
                  "
                />
                <strong>
                  {{ permission.name }}{{ permission.status === 'DISABLED' ? '（已停用）' : '' }}
                </strong>
                <code v-if="query" class="permission-code">{{ permission.code }}</code>
                <span class="status-pill">{{ typeNames[permission.type] }}</span>
                <slot name="badge" :permission="permission" />
              </label>
              <slot name="description" :permission="permission" />
            </div>
          </div>
        </template>
        <p v-if="!groups.length" class="empty-note">
          {{ query ? '没有匹配的权限。' : '此应用尚未登记权限。' }}
        </p>
      </div>
    </div>
  </div>
</template>
<style scoped>
.inline-apps,
.permission-rows {
  max-height: clamp(220px, 40vh, 420px);
  overflow-y: auto;
  overflow-wrap: anywhere;
}
.role-permission-value label {
  cursor: pointer;
}
.role-permission-value label:has(input:disabled) {
  color: var(--el-text-color-secondary);
  cursor: not-allowed;
}
.role-permission-row:has(input:checked) {
  background: #f5f7ff;
}
.role-permission-filter .prototype-search input[type='search'] {
  margin: 0;
  border: 0;
  background: transparent;
}
@media (max-width: 680px) {
  .inline-apps {
    max-height: 105px;
  }
}
</style>
