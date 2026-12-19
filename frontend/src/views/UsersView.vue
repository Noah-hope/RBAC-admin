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
const ownDepartment = ref<number>()
const status = ref('')
const includeChildren = ref(false)
const departmentNames = computed(() => new Map(departments.value.map((d) => [d.id, d.name])))
interface TreeNode extends Department {
  children: TreeNode[]
}
const tree = computed(() => {
  const nodes = new Map<number, TreeNode>(
    departments.value.map((d) => [d.id, { ...d, children: [] }]),
  )
  const roots: TreeNode[] = []
  for (const node of nodes.values()) {
    const parent = node.parentId === null ? undefined : nodes.get(node.parentId)
    if (parent) parent.children.push(node)
    else roots.push(node)
  }
  return { roots, nodes }
})
const allowedDepartments = computed(() => {
  const root = tree.value.nodes.get(ownDepartment.value!)
  return root ? flatten([root]) : []
})
function flatten(nodes: TreeNode[], depth = 0): { id: number; name: string }[] {
  return nodes.flatMap((node) => [
    { id: node.id, name: `${'　'.repeat(depth)}${node.name}` },
    ...flatten(node.children, depth + 1),
  ])
}
const choices = computed(() => flatten(tree.value.roots))
const dialog = ref<'user' | 'department' | ''>(''),
  editingId = ref<number>()
const form = reactive({
  username: '',
  name: '',
  initialPassword: '',
  phone: '',
  departmentId: undefined as number | undefined,
})
const deptForm = reactive({ name: '', parentId: null as number | null })
const departmentChoices = computed(() => {
  if (dialog.value !== 'department' || !editingId.value) return choices.value
  const node = tree.value.nodes.get(editingId.value)
  const excluded = new Set(node ? flatten([node]).map((n) => n.id) : [])
  return choices.value.filter((n) => !excluded.has(n.id))
})
const managementScope = computed(
  () => (departmentNames.value.get(ownDepartment.value!) ?? '本部门') + '及下级部门',
)
async function removeDepartment() {
  const node = selectedNode.value
  if (!node || !(await confirmAction('确定删除「' + node.name + '」？', '删除部门'))) return
  await run(() => api.deleteDepartment(node.id))
  if (!error.value) {
    selectedNode.value = undefined
    selectedDepartment.value = undefined
    page.value = 1
    await load()
  }
}
async function loadRows() {
  rows.value = await api.users({
    page: page.value,
    keyword: keyword.value,
    departmentId: selectedDepartment.value,
    includeChildren: selectedDepartment.value ? includeChildren.value : undefined,
    status: status.value,
  })
}
async function load() {
  await run(async () => {
    const [all, me] = await Promise.all([
      api.departments(),
      api.user(Number(session.user!.subject)),
    ])
    departments.value = all
    ownDepartment.value = me.departmentId
    selectedNode.value = all.find((d) => d.id === selectedDepartment.value)
    if (!allowedDepartments.value.some((d) => d.id === selectedDepartment.value))
      selectedDepartment.value = undefined
    await loadRows()
  })
}
function search() {
  page.value = 1
  void run(loadRows)
}
function filterDepartment(node?: Department) {
  selectedNode.value = node
  selectedDepartment.value = allowedDepartments.value.some((d) => d.id === node?.id)
    ? node?.id
    : undefined
  search()
}
async function openUser(row?: User) {
  await run(async () => {
    const user = row ? await api.user(row.id) : undefined
    editingId.value = user?.id
    Object.assign(form, {
      username: user?.username ?? '',
      name: user?.name ?? '',
      initialPassword: '',
      phone: user?.phone ?? '',
      departmentId: user?.departmentId ?? selectedDepartment.value ?? ownDepartment.value,
    })
    formError.value = ''
    dialog.value = 'user'
  })
}
function openDepartment(edit = false) {
  editingId.value = edit ? selectedNode.value?.id : undefined
  Object.assign(deptForm, {
    name: edit ? (selectedNode.value?.name ?? '') : '',
    parentId: edit
      ? (selectedNode.value?.parentId ?? null)
      : (selectedNode.value?.id ?? ownDepartment.value ?? null),
  })
  formError.value = ''
  dialog.value = 'department'
}
async function save() {
  const done = await runForm(async () => {
    if (dialog.value === 'user') {
      const input: UserInput = {
        username: form.username,
        name: form.name.trim(),
        phone: form.phone.trim(),
        departmentId: form.departmentId!,
      }
      if (editingId.value) await api.updateUser(editingId.value, input)
      else await api.createUser(input, form.initialPassword)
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
  if (
    !(await confirmAction(
      `确定${verb}「${user.name}」？` +
        (String(user.id) === session.user?.subject ? '这将影响当前登录账号。' : ''),
      verb + '用户',
      verb + '用户',
    ))
  )
    return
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
      <div
        v-if="
          ['department:create', 'department:edit', 'department:delete'].some((code) =>
            session.has(code),
          )
        "
        class="department-actions"
      >
        <ActionButton permission="department:create" @click="openDepartment()">
          新增部门
        </ActionButton>
        <ActionButton
          permission="department:edit"
          v-if="selectedNode"
          @click="openDepartment(true)"
        >
          编辑部门
        </ActionButton>
        <ActionButton
          permission="department:delete"
          v-if="selectedNode?.parentId"
          type="danger"
          @click="removeDepartment"
        >
          删除部门
        </ActionButton>
      </div>

      <el-button text class="all-departments" @click="filterDepartment()">全部可管理部门</el-button>
      <el-tree
        :data="tree.roots"
        :current-node-key="selectedNode?.id"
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
      <div class="list-filters">
        <select v-model="status" aria-label="筛选账号状态" @change="search">
          <option value="">全部状态</option>
          <option value="ACTIVE">正常</option>
          <option value="DISABLED">已停用</option>
        </select>
        <label v-if="selectedDepartment" class="inline-check">
          <input v-model="includeChildren" type="checkbox" @change="search" />
          包含下级部门
        </label>
        <span v-if="selectedNode && !selectedDepartment" class="muted">
          所选部门不在用户管理范围内，当前显示全部可管理用户。
        </span>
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
            {{ row.phone }}
          </template>
        </el-table-column>
        <el-table-column label="所属部门" min-width="120">
          <template #default="{ row }">
            {{ departmentNames.get(row.departmentId) ?? '#' + row.departmentId }}
          </template>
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
            <ActionButton text type="primary" permission="user:edit" @click="openUser(row)">
              编辑
            </ActionButton>

            <ActionButton permission="user:status" text type="primary" @click="changeUser(row)">
              {{ row.status === 'ACTIVE' ? '停用' : '启用' }}
            </ActionButton>
            <ActionButton
              permission="user:delete"
              text
              type="danger"
              @click="changeUser(row, true)"
            >
              删除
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
          <input id="user-name" v-model="form.name" pattern=".*\S.*" required maxlength="24" />
          <label for="user-username">用户名</label>
          <input
            id="user-username"
            v-model="form.username"
            pattern="\S+"
            required
            maxlength="32"
            autocomplete="off"
          />
          <label for="user-phone">手机号</label>
          <input
            id="user-phone"
            v-model="form.phone"
            type="tel"
            maxlength="24"
            autocomplete="tel"
            pattern=".*\S.*"
            required
          />
          <label for="user-department">所属部门</label>
          <select id="user-department" v-model="form.departmentId" required>
            <option
              v-for="department in allowedDepartments"
              :key="department.id"
              :value="department.id"
            >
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
        </template>
        <template v-else>
          <label for="department-name">部门名称</label>
          <input
            id="department-name"
            v-model="deptForm.name"
            pattern=".*\S.*"
            required
            maxlength="24"
          />
          <label for="department-parent">上级部门</label>
          <select
            id="department-parent"
            v-model="deptForm.parentId"
            :disabled="!!editingId && selectedNode?.parentId === null"
            required
          >
            <option v-if="editingId && selectedNode?.parentId === null" :value="null">
              无（根节点）
            </option>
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
