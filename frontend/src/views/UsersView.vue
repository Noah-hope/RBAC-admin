<script setup lang="ts">
import { computed, onMounted, onUnmounted, reactive, ref } from 'vue'
import { Plus, Search } from '@element-plus/icons-vue'
import { api } from '../api'
import type { Department, Page, User, UserInput } from '../api/types'
import { useSession } from '../stores/session'
import { confirmAction, useTask } from '../composables/useTask'
import ActionButton from '../components/ActionButton.vue'
import TaskError from '../components/TaskError.vue'
const session = useSession(),
  { busy, error, run } = useTask(),
  { busy: saving, error: formError, run: runForm } = useTask()
const departments = ref<Department[]>([]),
  selectedDepartment = ref<number>(),
  selectedNode = ref<Department>()
const rows = ref<Page<User>>({ items: [], page: 1, pageSize: 20, total: 0 }),
  page = ref(1),
  keyword = ref('')
function flatten(nodes: Department[], depth = 0): { id: number; name: string }[] {
  return nodes.flatMap((node) => [
    { id: node.id, name: `${'　'.repeat(depth)}${node.name}` },
    ...flatten(node.children, depth + 1),
  ])
}
const choices = computed(() => flatten(departments.value))
const dialog = ref<'user' | 'department' | ''>(''),
  editingId = ref<number>()
const form = reactive({
  username: '',
  name: '',
  initialPassword: '',
  phone: '',
  departmentId: undefined as number | undefined,
  status: 'ACTIVE' as 'ACTIVE' | 'DISABLED',
  departmentAdministrator: false,
})
const originalPhone = ref<string | null>(null)
const deptForm = reactive({ name: '', parentId: null as number | null })
const departmentChoices = computed(() => {
  if (dialog.value !== 'department' || !editingId.value) return choices.value
  function find(nodes: Department[]): Department | undefined {
    for (const n of nodes) {
      if (n.id === editingId.value) return n
      const found = find(n.children)
      if (found) return found
    }
  }
  const node = find(departments.value),
    excluded = new Set(node ? flatten([node]).map((n) => n.id) : [])
  return choices.value.filter((n) => !excluded.has(n.id))
})
const managementScope = computed(() =>
  session.totalAdmin ? '全部部门' : `${departments.value[0]?.name ?? '本部门'}及下级部门`,
)
async function loadRows() {
  rows.value = await api.users({
    page: page.value,
    keyword: keyword.value,
    departmentId: selectedDepartment.value,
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
  void run(loadRows)
}
function filterDepartment(node?: Department) {
  selectedNode.value = node
  selectedDepartment.value = node?.id
  search()
}
async function openUser(row?: User) {
  await run(async () => {
    const user = row ? await api.user(row.id) : undefined
    editingId.value = user?.id
    originalPhone.value = user?.phone ?? null
    Object.assign(form, {
      username: user?.username ?? '',
      name: user?.name ?? '',
      initialPassword: '',
      phone: user?.phone ?? '',
      departmentId:
        user?.department?.id ??
        selectedDepartment.value ??
        session.user?.departmentId ??
        choices.value[0]?.id,
      status: user?.status ?? 'ACTIVE',
      departmentAdministrator: user?.departmentAdministrator ?? false,
    })
    formError.value = ''
    dialog.value = 'user'
  })
}
function openDepartment(edit = false) {
  editingId.value = edit ? selectedNode.value?.id : undefined
  Object.assign(deptForm, {
    name: edit ? (selectedNode.value?.name ?? '') : '',
    parentId: edit ? (selectedNode.value?.parentId ?? null) : (selectedDepartment.value ?? null),
  })
  formError.value = ''
  dialog.value = 'department'
}
async function save() {
  const done = await runForm(async () => {
    if (dialog.value === 'user') {
      const input = { username: form.username, name: form.name, status: form.status } as UserInput
      const phone = form.phone.trim() || null
      if (!editingId.value || phone !== originalPhone.value) input.phone = phone
      if (!editingId.value || session.totalAdmin) input.departmentId = form.departmentId!
      if (!editingId.value) input.initialPassword = form.initialPassword
      if (session.totalAdmin) input.departmentAdministrator = form.departmentAdministrator
      await api.saveUser(editingId.value, input)
      form.initialPassword = ''
    } else await api.saveDepartment(editingId.value, deptForm.name, deptForm.parentId)
    dialog.value = ''
    return true
  }, '保存成功')
  if (done) {
    await load()
    await run(() => session.refresh())
  }
}
async function changeUser(user: User, remove = false) {
  const status = user.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  const verb = remove ? '删除' : status === 'ACTIVE' ? '启用' : '停用'
  if (!(await confirmAction(`确定${verb}「${user.name}」？`, verb + '用户', verb + '用户'))) return
  await run(async () => {
    if (remove) await api.deleteUser(user.id)
    else await api.setUserStatus(user.id, status)
  })
  if (!error.value) {
    if (remove && rows.value.items.length === 1 && page.value > 1) page.value--
    await load()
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
      <h1>用户与部门</h1>
      <p>维护部门、用户和账号状态。</p>
    </div>
    <ActionButton type="primary" permission="user:create" @click="openUser()">
      <el-icon><Plus /></el-icon>
      新增用户
    </ActionButton>
  </div>
  <TaskError :message="error" />
  <el-button v-if="error" @click="load">重新加载</el-button>
  <div class="organization-scope">
    <div class="scope">
      <strong>管理范围</strong>
      <span>{{ managementScope }}</span>
    </div>
  </div>
  <div class="organization-layout" v-loading="busy">
    <section class="panel department-panel">
      <div class="panel-heading"><h2>部门结构</h2></div>
      <div v-if="session.totalAdmin" class="department-actions">
        <ActionButton permission="department:create" @click="openDepartment()">
          新增部门
        </ActionButton>
        <ActionButton
          permission="department:update"
          v-if="selectedNode"
          @click="openDepartment(true)"
        >
          编辑部门
        </ActionButton>
      </div>

      <el-button text class="all-departments" @click="filterDepartment()">
        {{ session.totalAdmin ? '全部部门' : '全部可管理部门' }}
      </el-button>
      <el-tree
        :data="departments"
        node-key="id"
        default-expand-all
        :props="{ label: 'name', children: 'children' }"
        highlight-current
        :expand-on-click-node="false"
        @node-click="filterDepartment"
      />
    </section>
    <section class="panel">
      <div class="panel-heading">
        <h2>用户列表</h2>
        <label class="prototype-search">
          <el-icon><Search /></el-icon>
          <input
            v-model="keyword"
            type="search"
            maxlength="100"
            placeholder="搜索姓名或用户名"
            aria-label="搜索用户"
            @input="scheduleSearch"
            @keydown.enter.prevent="search"
          />
        </label>
      </div>
      <el-table :data="rows.items" empty-text="当前范围内没有匹配的用户。">
        <el-table-column label="用户" min-width="145">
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
        <el-table-column label="手机号" min-width="132">
          <template #default="{ row }">
            <span :class="{ muted: !row.phone }">{{ row.phone || '未填写' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="所属部门" min-width="120">
          <template #default="{ row }">{{ row.department?.name ?? '—' }}</template>
        </el-table-column>
        <el-table-column label="账号状态" width="95">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'danger'" effect="light">
              {{ row.status === 'ACTIVE' ? '正常' : '已停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="160" align="right">
          <template #default="{ row }">
            <ActionButton text type="primary" permission="user:update" @click="openUser(row)">
              编辑
            </ActionButton>
            <template v-if="row.id !== session.user?.id">
              <ActionButton permission="user:update" text type="primary" @click="changeUser(row)">
                {{ row.status === 'ACTIVE' ? '停用' : '启用' }}
              </ActionButton>
              <ActionButton
                permission="user:update"
                text
                type="danger"
                @click="changeUser(row, true)"
              >
                删除
              </ActionButton>
            </template>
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
  </div>
  <el-dialog
    :model-value="!!dialog"
    :title="
      dialog === 'user'
        ? editingId
          ? '编辑用户'
          : '新增用户'
        : editingId
          ? '编辑部门'
          : '新增部门'
    "
    width="490px"
    :close-on-click-modal="false"
    :close-on-press-escape="!saving"
    :before-close="
      (done: () => void) => {
        if (!saving) {
          dialog = ''
          form.initialPassword = ''
          done()
        }
      }
    "
  >
    <form id="organization-edit-form" @submit.prevent="save">
      <TaskError :message="formError" />
      <fieldset class="plain-fieldset form-stack" :disabled="saving">
        <template v-if="dialog === 'user'">
          <label for="user-name">姓名</label>
          <input id="user-name" v-model="form.name" required maxlength="24" />
          <label for="user-username">用户名</label>
          <input
            id="user-username"
            v-model="form.username"
            required
            maxlength="32"
            autocomplete="off"
          />
          <label for="user-phone">手机号</label>
          <input
            id="user-phone"
            v-model="form.phone"
            type="tel"
            maxlength="32"
            autocomplete="tel"
            placeholder="选填"
            pattern="\+?[0-9][0-9 \(\)\-]{0,31}"
          />
          <label for="user-department">所属部门</label>
          <select
            id="user-department"
            v-model="form.departmentId"
            :disabled="!!editingId && !session.totalAdmin"
            required
          >
            <option v-for="department in choices" :key="department.id" :value="department.id">
              {{ department.name }}
            </option>
          </select>
          <template v-if="!editingId">
            <label for="user-password">初始密码</label>
            <input
              id="user-password"
              v-model="form.initialPassword"
              type="password"
              required
              autocomplete="new-password"
            />
          </template>
          <label for="user-status">账号状态</label>
          <select id="user-status" v-model="form.status">
            <option value="ACTIVE">正常</option>
            <option value="DISABLED">停用</option>
          </select>
          <label v-if="session.totalAdmin" class="inline-check">
            <input type="checkbox" v-model="form.departmentAdministrator" />
            设为部门管理员
          </label>
        </template>
        <template v-else>
          <label for="department-name">部门名称</label>
          <input id="department-name" v-model="deptForm.name" required maxlength="24" />
          <label for="department-parent">上级部门</label>
          <select id="department-parent" v-model="deptForm.parentId">
            <option :value="null">无（根节点）</option>
            <option
              v-for="department in departmentChoices"
              :key="department.id"
              :value="department.id"
            >
              {{ department.name }}
            </option>
          </select>
        </template>
      </fieldset>
    </form>
    <template #footer>
      <div class="dialog-actions">
        <el-button
          :disabled="saving"
          @click="
            () => {
              dialog = ''
              form.initialPassword = ''
            }
          "
        >
          取消
        </el-button>
        <el-button
          native-type="submit"
          form="organization-edit-form"
          type="primary"
          :loading="saving"
        >
          {{ dialog === 'user' ? '保存用户' : '保存部门' }}
        </el-button>
      </div>
    </template>
  </el-dialog>
</template>
