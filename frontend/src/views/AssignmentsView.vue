<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { Search, User as UserIcon } from '@element-plus/icons-vue'
import { api } from '../api'
import type { Department, Page, RoleSummary, User, UserAuthorization } from '../api/types'
import { useSession } from '../stores/session'
import { confirmAction, useTask } from '../composables/useTask'
import ActionButton from '../components/ActionButton.vue'
import TaskError from '../components/TaskError.vue'
import AuthorizationPermissions from '../components/AuthorizationPermissions.vue'
import AuthorizationRoles from '../components/AuthorizationRoles.vue'
const session = useSession(),
  { busy, error, run } = useTask(),
  { busy: saving, error: formError, run: runForm } = useTask()
const rows = ref<Page<User>>({ items: [], page: 1, pageSize: 20, total: 0 }),
  page = ref(1),
  keyword = ref('')
const departments = ref<Department[]>([]),
  selectedUsers = ref<User[]>([]),
  table = ref<{ clearSelection: () => void }>()
const dialog = ref(false),
  action = ref<'REPLACE' | 'GRANT' | 'REVOKE'>('REPLACE'),
  target = ref<User>(),
  roleIds = ref<number[]>([]),
  roles = ref<RoleSummary[]>([]),
  detail = ref<UserAuthorization>()
async function loadRows() {
  rows.value = await api.users({
    page: page.value,
    keyword: keyword.value,
    includeDepartmentName: true,
  })
}
async function load() {
  await run(async () => {
    departments.value = (await api.departments()).departments
    await loadRows()
  })
}
function search() {
  page.value = 1
  table.value?.clearSelection()
  void run(loadRows)
}
async function open(mode: 'REPLACE' | 'GRANT' | 'REVOKE', user?: User) {
  await run(async () => {
    roles.value = await api.allRoles()
    target.value = user ? await api.user(user.id) : undefined
    action.value = mode
    roleIds.value = mode === 'REPLACE' ? target.value!.businessRoles.map((r) => r.id) : []
    formError.value = ''
    dialog.value = true
  })
}
async function showDetails(id: number) {
  await run(async () => {
    detail.value = await api.userAuthorization(id)
  })
}
async function save() {
  if (
    action.value === 'REPLACE' &&
    !roleIds.value.length &&
    !(await confirmAction(
      `将撤销「${target.value!.name}」的全部业务角色，是否继续？`,
      '撤销全部业务角色',
    ))
  )
    return
  const done = await runForm(async () => {
    if (action.value === 'REPLACE') await api.replaceRoles(target.value!.id, [...roleIds.value])
    else
      await api.batchRoles(
        action.value,
        selectedUsers.value.map((u) => u.id),
        [...roleIds.value],
      )
    dialog.value = false
    table.value?.clearSelection()
    return true
  }, '角色授权已更新')
  if (done) {
    await run(loadRows)
    await run(() => session.refresh())
  }
}
let searchTimer: ReturnType<typeof setTimeout>
function scheduleSearch() {
  clearTimeout(searchTimer)
  searchTimer = setTimeout(search, 240)
}
onUnmounted(() => clearTimeout(searchTimer))
onMounted(load)
</script>
<template>
  <div class="page-head">
    <div>
      <h1>用户授权</h1>
      <p>为管理范围内的用户分配或撤销已有角色。</p>
    </div>
  </div>
  <TaskError :message="error" />
  <div class="scope">
    <el-icon><UserIcon /></el-icon>
    <strong>管理范围</strong>
    <span>
      {{ session.totalAdmin ? '全部部门' : `${departments[0]?.name ?? '本部门'}及下级部门` }}
    </span>
  </div>
  <section class="panel" v-loading="busy">
    <div class="panel-heading">
      <h2>用户列表</h2>
      <label class="prototype-search">
        <el-icon><Search /></el-icon>
        <input
          v-model="keyword"
          type="search"
          placeholder="搜索姓名或部门"
          aria-label="搜索授权用户"
          maxlength="100"
          @input="scheduleSearch"
          @keydown.enter.prevent="search"
        />
      </label>
    </div>
    <div class="batch-tools" role="group" aria-label="批量授权">
      <span class="muted" aria-live="polite">已选 {{ selectedUsers.length }} 人</span>
      <div class="inline-actions">
        <ActionButton
          permission="assignment:batch"
          :disabled="!selectedUsers.length"
          @click="open('REVOKE')"
        >
          批量撤销
        </ActionButton>
        <ActionButton
          permission="assignment:batch"
          :disabled="!selectedUsers.length"
          @click="open('GRANT')"
        >
          批量分配
        </ActionButton>
      </div>
    </div>
    <el-table
      ref="table"
      :data="rows.items"
      row-key="id"
      @selection-change="(users: User[]) => (selectedUsers = users)"
      empty-text="没有匹配的用户。"
    >
      <el-table-column type="selection" width="48" reserve-selection />
      <el-table-column label="用户" min-width="160">
        <template #default="{ row }">
          <div class="person-cell">
            <span class="avatar square" aria-hidden="true">{{ row.name.slice(0, 1) }}</span>
            <div>
              <strong class="cell-title">{{ row.name }}</strong>
              <span class="cell-subtitle">{{ row.username }}</span>
            </div>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="所属部门" min-width="125">
        <template #default="{ row }">{{ row.department?.name ?? '—' }}</template>
      </el-table-column>
      <el-table-column label="操作" width="190" align="right">
        <template #default="{ row }">
          <el-button text type="primary" @click="showDetails(row.id)">详情</el-button>
          <ActionButton
            permission="assignment:manage"
            text
            type="primary"
            @click="open('REPLACE', row)"
          >
            分配角色
          </ActionButton>
        </template>
      </el-table-column>
    </el-table>
    <div class="pagination">
      <span class="muted">共 {{ rows.total }} 名用户</span>
      <el-pagination
        v-if="rows.total > rows.pageSize"
        v-model:current-page="page"
        :page-size="rows.pageSize"
        :total="rows.total"
        layout="prev, pager, next"
        @current-change="run(loadRows)"
      />
    </div>
  </section>
  <el-dialog :model-value="!!detail" title="用户授权详情" width="800px" @close="detail = undefined">
    <template v-if="detail">
      <div class="detail-heading">
        <h3>{{ detail.user.name }}</h3>
        <span
          class="status-pill"
          :class="detail.user.status === 'ACTIVE' ? 'positive' : 'inactive'"
        >
          {{ detail.user.status === 'ACTIVE' ? '正常' : '已停用' }}
        </span>
      </div>
      <p class="muted">
        {{ detail.user.username }} · {{ detail.user.department?.name ?? '未分配部门' }}
      </p>
      <section class="detail-section">
        <h3>拥有的角色</h3>
        <AuthorizationRoles :roles="detail.authorization.roles" />
      </section>
      <section class="detail-section">
        <h3>关联权限</h3>
        <AuthorizationPermissions :applications="detail.authorization.applications" />
      </section>
    </template>
    <template #footer><el-button @click="detail = undefined">关闭</el-button></template>
  </el-dialog>
  <el-dialog
    v-model="dialog"
    :title="
      action === 'REPLACE' ? '分配角色' : action === 'GRANT' ? '批量分配角色' : '批量撤销角色'
    "
    width="490px"
    :close-on-click-modal="false"
    :close-on-press-escape="!saving"
    :before-close="
      (done: () => void) => {
        if (!saving) done()
      }
    "
  >
    <form id="assignment-edit-form" @submit.prevent="save">
      <TaskError :message="formError" />
      <p class="muted assignment-target">
        {{ target?.name ?? '已选 ' + selectedUsers.length + ' 人' }}
      </p>
      <div class="checkbox-list">
        <div v-for="role in roles" :key="role.id" class="role-option">
          <label>
            <input
              v-model="roleIds"
              type="checkbox"
              :value="role.id"
              :disabled="saving"
              :aria-label="`选择角色 ${role.name}`"
            />
            <span>
              <strong>{{ role.name }}</strong>
              <small v-if="role.description">{{ role.description }}</small>
            </span>
          </label>
        </div>
        <p v-if="!roles.length" class="empty-note">尚无可分配的业务角色。</p>
      </div>
    </form>
    <template #footer>
      <div class="dialog-actions">
        <el-button :disabled="saving" @click="dialog = false">取消</el-button>
        <el-button
          type="primary"
          native-type="submit"
          form="assignment-edit-form"
          :loading="saving"
          :disabled="action !== 'REPLACE' && !roleIds.length"
        >
          保存分配
        </el-button>
      </div>
    </template>
  </el-dialog>
</template>
