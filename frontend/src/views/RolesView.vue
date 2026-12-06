<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { Plus, Search } from '@element-plus/icons-vue'
import { api } from '../api'
import type { Page, RoleDetails, RoleInput, RoleSummary } from '../api/types'
import { useSession } from '../stores/session'
import { confirmAction, useTask } from '../composables/useTask'
import ActionButton from '../components/ActionButton.vue'
import TaskError from '../components/TaskError.vue'
import AuthorizationPermissions from '../components/AuthorizationPermissions.vue'
import RoleEditor from '../components/RoleEditor.vue'
const session = useSession(),
  { busy, error, run } = useTask()
const rows = ref<Page<RoleSummary>>({ items: [], page: 1, pageSize: 20, total: 0 }),
  page = ref(1),
  keyword = ref(''),
  roleType = session.totalAdmin ? undefined : 'BUSINESS'
const editor = ref(false),
  seed = ref<RoleDetails>(),
  detail = ref<RoleDetails>()
async function load() {
  await run(async () => {
    rows.value = await api.roles({
      page: page.value,
      keyword: keyword.value,
      roleType,
    })
  })
}
function search() {
  page.value = 1
  void load()
}
function resetSearch() {
  keyword.value = ''
  search()
}
async function open(role?: RoleSummary) {
  await run(async () => {
    seed.value = role ? await api.role(role.id) : undefined
    editor.value = true
  })
}
async function showDetails(id: number) {
  await run(async () => {
    detail.value = await api.role(id)
  })
}
async function changeStatus(role: RoleSummary) {
  const status = role.status === 'DISABLED' ? 'ACTIVE' : 'DISABLED'
  const title = status === 'ACTIVE' ? '启用角色' : '停用角色'
  if (
    !(await confirmAction(
      '系统将进行检查，检查通过后允许' + title.slice(0, 2) + '。',
      title,
      title,
    ))
  )
    return
  await run(() => api.setRoleStatus(role.id, status))
  if (!error.value) await saved()
}
async function save(input: RoleInput) {
  await api.saveRole(seed.value?.id, input)
}
async function saved() {
  await load()
  await run(() => session.refresh())
}
async function remove(role: RoleSummary) {
  await run(async () => {
    if (await confirmAction(`确定删除「${role.name}」？`, '删除角色')) {
      await api.deleteRole(role.id)
      if (rows.value.items.length === 1 && page.value > 1) page.value--
      rows.value = await api.roles({
        page: page.value,
        keyword: keyword.value,
        roleType,
      })
    }
  })
}
onMounted(load)
</script>
<template>
  <div class="page-head">
    <div>
      <h1>角色管理</h1>
      <p>配置直接权限与继承角色，查看有效权限和配置来源。</p>
    </div>
    <ActionButton v-if="session.totalAdmin" permission="role:create" type="primary" @click="open()">
      <el-icon><Plus /></el-icon>
      新增角色
    </ActionButton>
  </div>
  <TaskError :message="error" />
  <form class="panel filter-panel" @submit.prevent="search">
    <div class="filter-fields">
      <label for="role-search-name">
        角色名称
        <el-input
          id="role-search-name"
          v-model="keyword"
          maxlength="100"
          placeholder="请输入角色名称"
          clearable
        />
      </label>
    </div>
    <div class="filter-actions">
      <el-button @click="resetSearch">重置</el-button>
      <el-button type="primary" native-type="submit">
        <el-icon><Search /></el-icon>
        搜索
      </el-button>
    </div>
  </form>
  <section class="panel" v-loading="busy">
    <div class="panel-heading"><h2>角色列表</h2></div>
    <el-table :data="rows.items" empty-text="没有匹配的角色，请调整搜索条件或新增角色。">
      <el-table-column label="角色名称" min-width="310">
        <template #default="{ row }">
          <div class="person-cell">
            <span class="avatar square" aria-hidden="true">{{ row.name.slice(0, 1) }}</span>
            <div>
              <strong class="cell-title">{{ row.name }}</strong>
              <span v-if="row.description" class="cell-subtitle">{{ row.description }}</span>
            </div>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="状态" min-width="130">
        <template #default="{ row }">
          <span class="status-pill" :class="row.status === 'DISABLED' ? 'inactive' : 'positive'">
            {{ row.status === 'DISABLED' ? '已停用' : '已启用' }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="255" align="right">
        <template #default="{ row }">
          <el-button text type="primary" @click="showDetails(row.id)">详情</el-button>
          <template v-if="session.totalAdmin && row.roleType === 'BUSINESS'">
            <ActionButton permission="role:update" text type="primary" @click="open(row)">
              编辑
            </ActionButton>
            <ActionButton permission="role:update" text type="primary" @click="changeStatus(row)">
              {{ row.status === 'DISABLED' ? '启用' : '停用' }}
            </ActionButton>
            <ActionButton permission="role:delete" text type="danger" @click="remove(row)">
              删除
            </ActionButton>
          </template>
        </template>
      </el-table-column>
    </el-table>
    <div class="pagination">
      <span class="muted">共 {{ rows.total }} 个角色</span>
      <el-pagination
        v-if="rows.total > rows.pageSize"
        v-model:current-page="page"
        :page-size="rows.pageSize"
        :total="rows.total"
        layout="prev, pager, next"
        @current-change="load"
      />
    </div>
  </section>
  <el-dialog :model-value="!!detail" title="角色详情" width="800px" @close="detail = undefined">
    <template v-if="detail">
      <div class="detail-heading">
        <h3>{{ detail.name }}</h3>
        <span class="status-pill" :class="detail.status === 'DISABLED' ? 'inactive' : 'positive'">
          {{ detail.status === 'DISABLED' ? '已停用' : '已启用' }}
        </span>
        <span v-if="detail.roleType !== 'BUSINESS'" class="status-pill">预置管理角色</span>
      </div>
      <p v-if="detail.description" class="muted">{{ detail.description }}</p>
      <div class="detail-parents">
        <p class="muted">父角色</p>
        <div class="tag-list">
          <span v-for="parent in detail.inheritedRoles" :key="parent.id" class="status-pill">
            {{ parent.name }}
          </span>
          <span v-if="!detail.inheritedRoles.length" class="muted">无</span>
        </div>
      </div>
      <section class="detail-section">
        <h3>关联权限</h3>
        <AuthorizationPermissions role :applications="detail.authorizedApplications ?? []" />
      </section>
    </template>
    <template #footer><el-button @click="detail = undefined">关闭</el-button></template>
  </el-dialog>
  <RoleEditor
    v-if="editor"
    :title="seed ? '配置角色与继承' : '新增角色'"
    :seed="seed"
    :editing-id="seed?.id"
    :save="save"
    @close="editor = false"
    @saved="saved"
  />
</template>
