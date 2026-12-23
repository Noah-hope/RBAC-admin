<script setup lang="ts">
import { computed, ref } from 'vue'
import { Close, Search } from '@element-plus/icons-vue'
import type { loadCatalog } from '../api'
import type { Constraint, Role, TargetType } from '../api/types'
import PermissionTree from './PermissionTree.vue'

const props = defineProps<{
  kind: Constraint['kind']
  targetType: TargetType
  roles: Role[]
  catalog: Awaited<ReturnType<typeof loadCatalog>>
  labels: Map<number, string>
}>()
const singleId = defineModel<number>('singleId')
const multipleIds = defineModel<number[]>('multipleIds', { required: true })
const requiredMode = ref(false)
const keyword = ref('')
const noun = computed(() => (props.targetType === 'UR' ? '角色' : '权限'))
const single = computed(
  () => props.kind === 'CARDINALITY' || (props.kind === 'COOCCURRENCE' && !requiredMode.value),
)
const disabledId = computed(() => (requiredMode.value ? singleId.value : undefined))
const singleIds = computed(() => (singleId.value === undefined ? [] : [singleId.value]))
const selected = computed(() => (single.value ? singleIds.value : multipleIds.value))
const groups = computed(() =>
  props.kind === 'COOCCURRENCE'
    ? [
        { name: '依赖项', ids: singleIds.value },
        { name: '前置项', ids: multipleIds.value },
      ]
    : [{ name: '已选' + noun.value, ids: selected.value }],
)
const choices = computed(() => {
  const query = keyword.value.trim().toLowerCase()
  return props.roles.filter((role) => role.name.toLowerCase().includes(query))
})

function changeMode(required: boolean) {
  requiredMode.value = required
  keyword.value = ''
}
function remove(id: number) {
  if (singleId.value === id) singleId.value = undefined
  else multipleIds.value = multipleIds.value.filter((item) => item !== id)
}
function toggle(id: number, checked: boolean) {
  if (!checked) return remove(id)
  if (single.value) {
    singleId.value = id
    // 更换依赖项时，不能把它自身保留为前置项。
    if (multipleIds.value.includes(id))
      multipleIds.value = multipleIds.value.filter((item) => item !== id)
  } else {
    multipleIds.value = [...multipleIds.value, id]
  }
}
function label(id: number) {
  return props.labels.get(id) ?? noun.value + ' #' + id
}
</script>

<template>
  <section class="detail-section members">
    <div class="section-heading">
      <template v-if="kind === 'COOCCURRENCE'">
        <div class="member-mode" role="group" aria-label="共现成员">
          <button
            v-for="(group, index) in groups"
            :key="group.name"
            type="button"
            :aria-label="group.name"
            :aria-pressed="requiredMode === (index === 1)"
            @click="changeMode(index === 1)"
          >
            {{ group.name }}
            <span>{{ group.ids.length }}</span>
          </button>
        </div>
        <span class="muted">
          {{ requiredMode ? '至少选择一项，必须全部拥有' : '选择一项，持有该项时须具备所有前置项' }}
        </span>
      </template>
      <template v-else>
        <h3>
          {{ kind === 'CARDINALITY' ? '受限' : '互斥' }}{{ noun }}
          <span v-if="kind === 'MUTEX'" class="status-pill">已选 {{ multipleIds.length }} 项</span>
        </h3>
        <span class="muted">{{ single ? '仅选一项' : '至少选择两项，最多同时拥有一项' }}</span>
      </template>
    </div>
    <PermissionTree
      v-if="targetType === 'RP'"
      :catalog="catalog"
      :selected-ids="selected"
      :single="single"
      :disabled-id="disabledId"
      action="选择权限"
      @toggle="toggle"
    >
      <template #badge="{ permission }">
        <span v-if="permission.id === disabledId" class="status-pill">已选为依赖项</span>
      </template>
    </PermissionTree>
    <template v-else>
      <label class="prototype-search">
        <el-icon><Search /></el-icon>
        <input
          v-model="keyword"
          type="search"
          aria-label="搜索角色"
          placeholder="搜索角色名称"
          @keydown.enter.prevent
        />
      </label>
      <div class="role-choices">
        <label v-for="role in choices" :key="role.id" class="check-card">
          <input
            :key="single ? 'single' : 'multiple'"
            :type="single ? 'radio' : 'checkbox'"
            :name="single ? 'constraint-role' : undefined"
            :value="role.id"
            :aria-label="'选择角色 ' + role.name"
            :checked="selected.includes(role.id)"
            :disabled="role.id === disabledId"
            @change="toggle(role.id, ($event.target as HTMLInputElement).checked)"
          />
          <span>
            <strong>{{ role.name }}{{ role.status === 'DISABLED' ? '（已停用）' : '' }}</strong>
            <small v-if="role.id === disabledId">已选为依赖项</small>
            <small v-else-if="role.description">{{ role.description }}</small>
          </span>
        </label>
      </div>
      <p v-if="!choices.length" class="empty-note">没有匹配的角色。</p>
    </template>
    <div class="member-summary">
      <div v-for="group in groups" :key="group.name" class="picked">
        <strong>{{ group.name }}</strong>
        <span v-if="!group.ids.length" class="muted">尚未选择</span>
        <button
          v-for="id in group.ids"
          :key="id"
          :aria-label="'移除 ' + label(id)"
          type="button"
          @click="remove(id)"
        >
          {{ label(id) }}
          <el-icon><Close /></el-icon>
        </button>
      </div>
    </div>
  </section>
</template>

<style scoped>
.section-heading {
  flex-wrap: wrap;
  gap: 8px;
}
.member-mode {
  display: inline-flex;
  padding: 3px;
  border-radius: 8px;
  background: #f2f4fa;
}
.member-mode button {
  display: flex;
  align-items: center;
  gap: 8px;
  border: 0;
  border-radius: 6px;
  padding: 6px 14px;
  color: var(--el-text-color-secondary);
  background: transparent;
}
.member-mode button[aria-pressed='true'] {
  background: white;
  color: var(--el-color-primary);
  font-weight: 600;
  box-shadow: 0 1px 3px #17233f20;
}
.member-mode span {
  padding: 0 6px;
  border-radius: 10px;
  background: var(--el-color-primary-light-9);
  font-size: 12px;
}
.prototype-search {
  width: 100%;
}
.prototype-search input[type='search'] {
  border: 0;
  margin: 0;
  background: transparent;
}
.role-choices {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(150px, 100%), 1fr));
  gap: 9px;
  margin-top: 12px;
  max-height: 35vh;
  overflow-y: auto;
}
.check-card {
  min-width: 0;
  overflow-wrap: anywhere;
}
.check-card:has(input:disabled) {
  cursor: not-allowed;
  background: #f6f8fc;
  color: var(--el-text-color-secondary);
}
.member-summary {
  margin-top: 16px;
  padding-top: 12px;
  border-top: 1px solid var(--el-border-color);
  max-height: 18vh;
  overflow-y: auto;
}
.picked {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  font-size: 13px;
  min-height: 28px;
}
.picked + .picked {
  margin-top: 8px;
}
.picked strong {
  margin-right: 4px;
}
.picked button {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  max-width: 100%;
  padding: 3px 8px;
  border: 1px solid var(--el-color-primary-light-8);
  border-radius: 6px;
  color: var(--el-color-primary-dark-2);
  background: var(--el-color-primary-light-9);
  text-align: left;
  overflow-wrap: anywhere;
}
.picked button:hover {
  border-color: var(--el-color-primary-light-5);
}
.picked .el-icon {
  flex-shrink: 0;
}
</style>
