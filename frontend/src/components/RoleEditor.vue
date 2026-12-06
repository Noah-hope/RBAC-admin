<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ArrowRight, Search } from '@element-plus/icons-vue'
import { api } from '../api'
import type { Catalog, RoleDetails, RoleInput, RoleRequest } from '../api/types'
import {
  directDisabled,
  parentCandidates,
  previewPermissions,
  toggleDirect,
} from '../domain/role-config'
import { useTask } from '../composables/useTask'
import TaskError from './TaskError.vue'
const props = defineProps<{
  title: string
  seed?: RoleDetails | RoleRequest
  editingId?: number
  readonly?: boolean
  submitLabel?: string
  save?: (input: RoleInput) => Promise<unknown>
}>()
const emit = defineEmits<{ close: []; saved: [] }>()
const { busy, error, run } = useTask()
const ready = ref(false),
  catalog = ref<Catalog>({ applications: [] }),
  roles = ref<RoleDetails[]>([]),
  selectedApp = ref<number>()
const keyword = ref('')
const collapsed = ref(new Set<number>())
const form = reactive<RoleInput>({
  name: props.seed?.name ?? '',
  description: props.seed?.description ?? '',
  permissionIds: [...(props.seed?.permissionIds ?? [])],
  inheritedRoleIds: props.seed?.inheritedRoles.map((r) => r.id) ?? [],
})
const originalDirect = props.editingId ? [...form.permissionIds] : []
const allPermissions = computed(() => catalog.value.applications.flatMap((a) => a.permissions))
const parents = computed(() => roles.value.filter((r) => form.inheritedRoleIds.includes(r.id)))
const inherited = computed(
  () => new Set(parents.value.flatMap((r) => r.effectivePermissions.map((p) => p.id))),
)
watch(inherited, (inheritedIds) => {
  if (!props.readonly)
    form.permissionIds = form.permissionIds.filter(
      (id) => !inheritedIds.has(id) || originalDirect.includes(id),
    )
})
const preview = computed(() =>
  previewPermissions(allPermissions.value, form.permissionIds, parents.value, {
    id: props.editingId ?? 0,
    name: form.name || '当前角色',
  }),
)
const candidates = computed(() => parentCandidates(roles.value, props.editingId))
const missingParents = computed(() =>
  form.inheritedRoleIds.filter((id) => !roles.value.some((r) => r.id === id)),
)
const app = computed(() => catalog.value.applications.find((a) => a.id === selectedApp.value))
const menuMissing = computed(() =>
  preview.value.find(
    (p) => p.type === 'BUTTON' && !preview.value.some((menu) => menu.id === p.parentId),
  ),
)
const repeated = computed(() =>
  form.permissionIds.find((id) => directDisabled(id, originalDirect, inherited.value)),
)
const validation = computed(() =>
  missingParents.value.length
    ? '存在已删除的父角色，请移除后重新选择。'
    : repeated.value
      ? '已有继承权限不能新增为重复的直接配置，请取消重复的直接勾选。'
      : menuMissing.value
        ? `按钮「${menuMissing.value.name}」缺少所属菜单，请补充菜单权限。`
        : '',
)
const sourceById = computed(
  () => new Map(preview.value.map((permission) => [permission.id, permission])),
)
const groups = computed(() => {
  const entries = app.value?.permissions ?? []
  const query = keyword.value.trim().toLowerCase()
  const matches = (permission: { name: string; code: string }) =>
    !query || (permission.name + ' ' + permission.code).toLowerCase().includes(query)
  return entries
    .filter((permission) => permission.type !== 'BUTTON')
    .flatMap((root) => {
      const children = entries.filter((permission) => permission.parentId === root.id)
      const matching = matches(root) ? children : children.filter(matches)
      return matches(root) || matching.length ? [{ root, children: matching }] : []
    })
})
const typeNames = { MENU: '菜单', BUTTON: '按钮', LOGIN: '登录权' }
function chooseApplication(id: number) {
  selectedApp.value = id
  keyword.value = ''
  collapsed.value.clear()
}
function toggleGroup(id: number) {
  if (collapsed.value.has(id)) collapsed.value.delete(id)
  else collapsed.value.add(id)
}
async function load() {
  await run(async () => {
    const [loaded, summaries] = await Promise.all([api.catalog(), api.allRoles()])
    const details = await Promise.all(summaries.map((role) => api.role(role.id)))
    catalog.value = loaded
    roles.value = details
    selectedApp.value = loaded.applications[0]?.id
    ready.value = true
  })
}
function toggle(id: number, checked: boolean) {
  form.permissionIds = toggleDirect(form, id, checked, allPermissions.value, inherited.value)
}
async function submit() {
  if (validation.value || !props.save) return
  await run(async () => {
    await props.save!({
      name: form.name.trim(),
      description: form.description.trim(),
      permissionIds: [...form.permissionIds],
      inheritedRoleIds: [...form.inheritedRoleIds],
    })
    emit('saved')
    emit('close')
  }, '配置已保存')
}
onMounted(load)
</script>
<template>
  <el-dialog
    :model-value="true"
    :title="title"
    width="960px"
    class="role-editor"
    :close-on-click-modal="false"
    :close-on-press-escape="!busy"
    :before-close="
      (done: () => void) => {
        if (!busy) {
          done()
          emit('close')
        }
      }
    "
  >
    <form id="role-edit-form" @submit.prevent="submit" v-loading="busy">
      <TaskError :message="error" />
      <el-button v-if="!ready && error" @click="load">重新加载</el-button>
      <template v-if="ready">
        <fieldset :disabled="busy" class="plain-fieldset">
          <div class="form-grid">
            <div>
              <label for="role-name">角色名称</label>
              <input
                id="role-name"
                v-model="form.name"
                :disabled="readonly"
                required
                maxlength="24"
                placeholder="例如：课程助教"
              />
            </div>
            <div>
              <label for="role-description">角色说明</label>
              <input
                id="role-description"
                v-model="form.description"
                :disabled="readonly"
                maxlength="48"
                placeholder="说明角色的工作职责"
              />
            </div>
          </div>
          <section class="parent-picker">
            <div class="section-heading">
              <h3>父角色</h3>
            </div>
            <div class="parent-options">
              <label v-for="role in candidates" :key="role.id" class="check-card">
                <input
                  type="checkbox"
                  :disabled="readonly"
                  :value="role.id"
                  v-model="form.inheritedRoleIds"
                  :aria-label="`继承 ${role.name}`"
                />
                <span>
                  <strong>{{ role.name }}</strong>
                  <small v-if="role.description">{{ role.description }}</small>
                </span>
              </label>
              <p v-if="!candidates.length" class="muted">暂无可选父角色。</p>
            </div>
            <div v-for="id in missingParents" :key="id" class="missing-parent">
              已删除：{{ seed?.inheritedRoles.find((r) => r.id === id)?.name ?? id }}
              <el-button
                v-if="!readonly"
                type="danger"
                text
                @click="form.inheritedRoleIds = form.inheritedRoleIds.filter((p) => p !== id)"
              >
                移除父角色
              </el-button>
            </div>
          </section>
          <p v-if="readonly && missingParents.length" class="muted">
            父角色已删除，无法计算完整有效权限。
          </p>
          <section v-else class="detail-section">
            <div class="section-heading">
              <h3>应用权限</h3>
              <div class="permission-legend muted">
                <span class="status-pill positive">直接</span>
                可编辑
                <span class="status-pill inherited">继承</span>
                只读
                <span class="status-pill warning">直接 + 继承</span>
                可取消直接配置
              </div>
            </div>
            <div class="role-config-grid">
              <div class="inline-apps" role="group" aria-label="业务应用">
                <button
                  v-for="item in catalog.applications"
                  :key="item.id"
                  type="button"
                  class="app-choice"
                  :class="{ selected: selectedApp === item.id }"
                  :aria-pressed="selectedApp === item.id"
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
                      type="search"
                      aria-label="搜索当前应用的权限"
                      placeholder="搜索权限名称或标识"
                    />
                  </label>
                </div>
                <template v-for="group in groups" :key="group.root.id">
                  <div
                    v-for="permission in [
                      group.root,
                      ...(!collapsed.has(group.root.id) || keyword ? group.children : []),
                    ]"
                    :key="permission.id"
                    class="role-permission-row"
                    :class="{ 'is-child': permission.type === 'BUTTON' }"
                  >
                    <button
                      v-if="permission.id === group.root.id && group.children.length && !keyword"
                      type="button"
                      class="menu-toggle"
                      :aria-expanded="!collapsed.has(permission.id)"
                      :aria-label="
                        (collapsed.has(permission.id) ? '展开' : '收起') + permission.name
                      "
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
                          type="checkbox"
                          :aria-label="`直接配置 ${permission.name}`"
                          :checked="
                            form.permissionIds.includes(permission.id) ||
                            inherited.has(permission.id)
                          "
                          :disabled="
                            readonly || directDisabled(permission.id, originalDirect, inherited)
                          "
                          @change="
                            toggle(permission.id, ($event.target as HTMLInputElement).checked)
                          "
                        />
                        <strong>{{ permission.name }}</strong>
                        <code v-if="keyword" class="permission-code">{{ permission.code }}</code>
                        <span class="status-pill">{{ typeNames[permission.type] }}</span>
                        <span
                          v-if="sourceById.has(permission.id)"
                          class="status-pill"
                          :class="{
                            positive: sourceById.get(permission.id)?.acquisition === 'DIRECT',
                            inherited: sourceById.get(permission.id)?.acquisition === 'INHERITED',
                            warning: sourceById.get(permission.id)?.acquisition === 'BOTH',
                          }"
                        >
                          {{
                            sourceById.get(permission.id)?.acquisition === 'BOTH'
                              ? '直接 + 继承'
                              : sourceById.get(permission.id)?.acquisition === 'DIRECT'
                                ? '直接'
                                : '继承'
                          }}
                        </span>
                      </label>
                      <small v-if="sourceById.has(permission.id)" class="muted">
                        配置来源：{{
                          sourceById
                            .get(permission.id)
                            ?.sourceRoles.map((role) => role.name)
                            .join('、')
                        }}
                      </small>
                    </div>
                  </div>
                </template>
                <p v-if="!groups.length" class="empty-note">
                  {{ keyword ? '没有匹配的权限。' : '此应用尚未登记权限。' }}
                </p>
              </div>
            </div>
          </section>
        </fieldset>
        <el-alert
          v-if="!readonly && validation"
          :title="validation"
          type="warning"
          :closable="false"
          show-icon
          class="task-error"
        />
      </template>
    </form>
    <template #footer>
      <div class="dialog-actions">
        <span class="muted" v-if="!readonly">
          直接权限 {{ form.permissionIds.length }} 项 · 有效权限 {{ preview.length }} 项
        </span>
        <el-button :disabled="busy" @click="emit('close')">
          {{ readonly ? '关闭' : '取消' }}
        </el-button>
        <el-button
          v-if="!readonly"
          native-type="submit"
          form="role-edit-form"
          type="primary"
          :loading="busy"
          :disabled="!ready || !!validation || !form.name.trim()"
        >
          {{ submitLabel ?? '保存角色' }}
        </el-button>
      </div>
    </template>
  </el-dialog>
</template>
