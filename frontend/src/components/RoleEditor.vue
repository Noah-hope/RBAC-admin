<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useSession } from '../stores/session'
import { api, loadCatalog } from '../api'
import type { Role, RoleInput } from '../api/types'
import {
  inheritedRoles,
  parentCandidates,
  previewPermissions,
  toggleDirect,
} from '../domain/role-config'
import { useTask } from '../composables/useTask'
import PermissionTree from './PermissionTree.vue'
import TaskError from './TaskError.vue'
const props = defineProps<{
  title: string
  seed?: Role
  editingId?: number
  save: (input: RoleInput) => Promise<unknown>
}>()
const emit = defineEmits<{ close: []; saved: [] }>()
const { busy, error, run } = useTask()
const session = useSession()
const ready = ref(false),
  catalog = ref<Awaited<ReturnType<typeof loadCatalog>>>([]),
  roles = ref<Role[]>([])
const form = reactive<RoleInput>({
  name: props.seed?.name ?? '',
  description: props.seed?.description ?? '',
  permissionIds: [...(props.seed?.permissionIds ?? [])],
  parentRoleIds: [...(props.seed?.parentRoleIds ?? [])],
})
const allPermissions = computed(() => catalog.value.flatMap((a) => a.permissions))
const parents = computed(() => inheritedRoles(roles.value, form.parentRoleIds))
const inherited = computed(() => new Set(parents.value.flatMap((r) => r.permissionIds)))
const preview = computed(() =>
  previewPermissions(allPermissions.value, form.permissionIds, parents.value, {
    id: props.editingId ?? 0,
    name: form.name || '当前角色',
  }),
)
const candidates = computed(() => parentCandidates(roles.value, props.editingId))
const missingParents = computed(() =>
  form.parentRoleIds.filter((id) => !roles.value.some((r) => r.id === id)),
)
const menuMissing = computed(() =>
  preview.value.find(
    (p) => p.parentId !== null && !preview.value.some((menu) => menu.id === p.parentId),
  ),
)
const validation = computed(() =>
  missingParents.value.length
    ? '存在已删除的父角色，请移除后重新选择。'
    : menuMissing.value
      ? `按钮「${menuMissing.value.name}」缺少所属菜单，请补充菜单权限。`
      : '',
)
const sourceById = computed(
  () => new Map(preview.value.map((permission) => [permission.id, permission])),
)
async function load() {
  await run(async () => {
    const [loaded, allRoles] = await Promise.all([
      session.has('application:view') ? loadCatalog() : Promise.resolve([]),
      api.allRoles(),
    ])
    catalog.value = loaded
    roles.value = allRoles
    ready.value = true
  })
}
function toggle(id: number, checked: boolean) {
  form.permissionIds = toggleDirect(form, id, checked, allPermissions.value, inherited.value)
}
async function submit() {
  if (validation.value) return
  await run(async () => {
    await props.save({
      name: form.name.trim(),
      description: form.description.trim(),
      permissionIds: [...form.permissionIds],
      parentRoleIds: [...form.parentRoleIds],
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
                required
                maxlength="24"
                placeholder="例如 课程助教"
              />
            </div>
            <div>
              <label for="role-description">角色说明</label>
              <input
                id="role-description"
                v-model="form.description"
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
                  :value="role.id"
                  v-model="form.parentRoleIds"
                  :aria-label="`继承 ${role.name}`"
                />
                <span>
                  <strong>
                    {{ role.name }}{{ role.status === 'DISABLED' ? '（已停用）' : '' }}
                  </strong>
                  <small v-if="role.description">{{ role.description }}</small>
                </span>
              </label>
              <p v-if="!candidates.length" class="muted">暂无可选父角色。</p>
            </div>
            <div v-for="id in missingParents" :key="id" class="missing-parent">
              已删除 #{{ id }}
              <el-button
                type="danger"
                text
                @click="form.parentRoleIds = form.parentRoleIds.filter((p) => p !== id)"
              >
                移除父角色
              </el-button>
            </div>
          </section>
          <p v-if="!session.has('application:view')" class="muted">
            没有读取应用目录的权限，保存时会保留原有直接权限。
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
            <PermissionTree
              :catalog="catalog"
              :selected-ids="form.permissionIds"
              action="直接配置"
              @toggle="toggle"
            >
              <template #badge="{ permission }">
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
              </template>
              <template #description="{ permission }">
                <small v-if="sourceById.has(permission.id)" class="muted">
                  配置来源：{{
                    sourceById
                      .get(permission.id)
                      ?.sourceRoles.map((role) => role.name)
                      .join('、')
                  }}
                </small>
              </template>
            </PermissionTree>
          </section>
        </fieldset>
        <el-alert
          v-if="validation"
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
        <span class="muted">
          直接权限 {{ form.permissionIds.length }} 项
          <template v-if="catalog.length">· 配置合计 {{ preview.length }} 项</template>
        </span>
        <el-button :disabled="busy" @click="emit('close')">取消</el-button>
        <el-button
          native-type="submit"
          form="role-edit-form"
          type="primary"
          :loading="busy"
          :disabled="!ready || !!validation || !form.name.trim()"
        >
          保存角色
        </el-button>
      </div>
    </template>
  </el-dialog>
</template>
