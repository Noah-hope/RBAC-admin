<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { Plus, ArrowRight } from '@element-plus/icons-vue'
import { api } from '../api'
import type {
  Application,
  ApiInput,
  Endpoint,
  PermissionInput,
  ApiRecord,
  Permission,
  Status,
} from '../api/types'
import { useTask, confirmAction } from '../composables/useTask'
import { useSession } from '../stores/session'
import { methods } from '../api/types'
import ActionButton from '../components/ActionButton.vue'
import TaskError from '../components/TaskError.vue'
const session = useSession(),
  { busy, error, run } = useTask()
const { busy: formBusy, error: formError, run: runForm } = useTask()
const apps = ref<Application[]>([]),
  appId = ref<number>(),
  tab = ref('permissions')
const catalog = ref<Permission[]>([])
const registry = ref<ApiRecord[]>([])
const activeApp = computed(() => apps.value.find((a) => a.id === appId.value))
const menus = computed(() =>
  catalog.value.filter((p) => p.type === 'MENU' && p.id !== editingId.value),
)
const permissions = computed(() =>
  catalog.value
    .filter((p) => p.parentId === null)
    .flatMap((root) => [root, ...catalog.value.filter((child) => child.parentId === root.id)]),
)
const filter = reactive({ keyword: '', method: '', permissionId: 0 })
const filteredApis = computed(() =>
  registry.value.filter(
    (a) =>
      (!filter.method || a.httpMethod === filter.method) &&
      (!filter.permissionId || a.permissionIds.includes(filter.permissionId)) &&
      [a.operationId, a.path].some((t) =>
        t.toLowerCase().includes(filter.keyword.trim().toLowerCase()),
      ),
  ),
)
function permissionName(id: number) {
  return catalog.value.find((p) => p.id === id)?.name ?? '#' + id
}
const collapsedMenus = ref(new Set<number>())
const visiblePermissions = computed(() =>
  permissions.value.filter((p) => p.parentId === null || !collapsedMenus.value.has(p.parentId)),
)
function toggleMenu(id: number) {
  if (collapsedMenus.value.has(id)) collapsedMenus.value.delete(id)
  else collapsedMenus.value.add(id)
}
function hasButtons(id: number) {
  return catalog.value.some((item) => item.parentId === id)
}
function permissionRowClass({ row }: { row: { type: string } }) {
  return row.type === 'MENU' ? 'catalog-menu' : 'catalog-button'
}
const dialog = ref<'app' | 'permission' | 'api' | ''>(''),
  editingId = ref<number>()
const appForm = reactive({ name: '', code: '' })
const permissionForm = reactive<PermissionInput>({
  name: '',
  code: '',
  type: 'MENU',
  parentId: null,
  apiIds: [],
})
const apiForm = reactive<ApiInput>({
  operationId: '',
  httpMethod: 'GET',
  path: '',
  permissionIds: [],
})
const linkedApiId = ref<number>()
const inlineApis = ref<(Endpoint & { key: number })[]>([])
let draftKey = 0
const linkedPermission = ref<Permission>()
const linkedApis = computed(() =>
  registry.value.filter((item) => linkedPermission.value?.apiIds.includes(item.id)),
)
const remainingApis = computed(() =>
  registry.value.filter((record) => !permissionForm.apiIds.includes(record.id)),
)
function addInlineApi() {
  inlineApis.value.push({ key: draftKey++, operationId: '', httpMethod: 'GET', path: '' })
}
function linkExisting() {
  if (linkedApiId.value === undefined) return
  permissionForm.apiIds.push(linkedApiId.value)
  linkedApiId.value = undefined
}
function showLinks(permission: Permission) {
  linkedPermission.value = permission
}
async function changeResource(
  kind: '应用' | '权限',
  id: number,
  status: Status | undefined,
  name: string,
  remove = false,
) {
  const next = status === 'DISABLED' ? 'ACTIVE' : 'DISABLED'
  const verb = remove ? '删除' : next === 'ACTIVE' ? '启用' : '停用'
  const title = verb + kind
  const disablingCenter =
    kind === '应用' &&
    activeApp.value?.code === 'permission-center' &&
    next === 'DISABLED' &&
    !remove
  const message = disablingCenter
    ? '停用后，所有用户都将无法登录权限管理系统，也无法在此恢复应用。确认停用？'
    : '确定' + verb + '「' + name + '」？'
  if (!(await confirmAction(message, title, title))) return
  await run(async () => {
    if (kind === '应用') {
      if (remove) {
        await api.deleteApplication(id)
        resetCatalog()
      } else await api.setApplicationStatus(id, next)
    } else if (remove) await api.deletePermission(appId.value!, id)
    else await api.setPermissionStatus(appId.value!, id, next)
  })
  if (!error.value) {
    await load()
    await run(() => session.refresh())
  }
}
async function selectedData() {
  catalog.value = []
  registry.value = []
  if (!appId.value) return
  const id = appId.value
  const [loaded, apis] = await Promise.all([api.permissions(id), api.allApis(id)])
  if (id === appId.value) {
    catalog.value = loaded
    registry.value = apis
  }
}
async function load() {
  await run(async () => {
    apps.value = await api.allApplications()
    appId.value = apps.value.some((a) => a.id === appId.value) ? appId.value : apps.value[0]?.id
    await selectedData()
  })
}
async function selectApp(id: number) {
  appId.value = id
  resetCatalog()
  await run(selectedData)
}
function resetCatalog() {
  collapsedMenus.value.clear()
  Object.assign(filter, { keyword: '', method: '', permissionId: 0 })
}
function openApp(edit = false) {
  editingId.value = edit ? appId.value : undefined
  Object.assign(
    appForm,
    edit ? { name: activeApp.value!.name, code: activeApp.value!.code } : { name: '', code: '' },
  )
  formError.value = ''
  dialog.value = 'app'
}
async function openPermission(id?: number) {
  await run(async () => {
    editingId.value = id
    const details = id ? await api.permission(appId.value!, id) : undefined
    linkedApiId.value = undefined
    inlineApis.value = []
    Object.assign(
      permissionForm,
      details
        ? {
            name: details.name,
            code: details.code,
            type: details.type,
            parentId: details.parentId,
            apiIds: [...details.apiIds],
          }
        : { name: '', code: '', type: 'MENU', parentId: null, apiIds: [] },
    )
    formError.value = ''
    dialog.value = 'permission'
  })
}
function openApi(record?: ApiRecord) {
  editingId.value = record?.id
  Object.assign(
    apiForm,
    record
      ? {
          operationId: record.operationId,
          httpMethod: record.httpMethod,
          path: record.path,
          permissionIds: [...record.permissionIds],
        }
      : { operationId: '', httpMethod: 'GET', path: '', permissionIds: [] },
  )
  formError.value = ''
  dialog.value = 'api'
}
async function save() {
  const result = await runForm(async () => {
    if (dialog.value === 'app') {
      const saved = await api.saveApplication(
        editingId.value,
        appForm.name.trim(),
        appForm.code.trim(),
      )
      if (appId.value !== saved.id) resetCatalog()
      appId.value = saved.id
    } else if (dialog.value === 'permission') {
      if (
        permissionForm.code === 'application:login' &&
        (permissionForm.type !== 'BUTTON' || permissionForm.parentId !== null)
      )
        throw new Error('登录权限须为独立按钮。')
      while (inlineApis.value.length) {
        const { operationId, httpMethod, path } = inlineApis.value[0]!
        const record = await api.saveApi(appId.value!, undefined, {
          operationId,
          httpMethod,
          path,
          permissionIds: [],
        })
        registry.value.push(record)
        permissionForm.apiIds.push(record.id)
        inlineApis.value.shift()
      }
      await api.savePermission(appId.value!, editingId.value, {
        ...permissionForm,
        parentId: permissionForm.type === 'MENU' ? null : permissionForm.parentId,
      })
    } else await api.saveApi(appId.value!, editingId.value, { ...apiForm })
    dialog.value = ''
    return true
  }, '保存成功')
  if (result) {
    await load()
    await run(() => session.refresh())
  }
}
async function removeApi(record: ApiRecord) {
  if (!(await confirmAction(`确定删除接口「${record.operationId}」？`, '删除接口登记'))) return
  await run(async () => {
    await api.deleteApi(appId.value!, record.id)
    await selectedData()
  }, '接口登记已删除')
}
onMounted(load)
</script>
<template>
  <div class="page-head">
    <div>
      <h1>应用与权限</h1>
      <p>统一配置各应用的菜单、按钮及关联接口。</p>
    </div>
    <ActionButton permission="application:create" type="primary" @click="openApp()">
      <el-icon><Plus /></el-icon>
      新增应用
    </ActionButton>
  </div>
  <TaskError :message="error" />
  <el-button v-if="error" @click="load">重新加载</el-button>
  <div class="toolbar-tabs" role="tablist" aria-label="应用配置">
    <button
      type="button"
      role="tab"
      :aria-selected="tab === 'permissions'"
      :class="{ active: tab === 'permissions' }"
      @click="tab = 'permissions'"
    >
      权限目录
      <span class="count">{{ catalog.length }}</span>
    </button>
    <button
      type="button"
      role="tab"
      :aria-selected="tab === 'apis'"
      :class="{ active: tab === 'apis' }"
      @click="tab = 'apis'"
    >
      API 接口清单
      <span class="count">{{ registry.length }}</span>
    </button>
  </div>
  <div class="catalog-layout" v-loading="busy">
    <section class="panel app-list">
      <div class="panel-heading">
        <h2>应用列表</h2>
      </div>
      <button
        v-for="app in apps"
        :key="app.id"
        class="app-choice"
        :class="{ selected: app.id === appId }"
        @click="selectApp(app.id)"
      >
        <span
          class="app-mark"
          :class="{ 'is-external': app.code !== 'permission-center' }"
          aria-hidden="true"
        >
          {{ app.name.slice(0, 1) }}
        </span>
        <span>
          <strong>{{ app.name }}</strong>
        </span>
      </button>
      <p v-if="!apps.length && !busy" class="empty-note">尚未登记应用，请新增应用。</p>
    </section>
    <section class="panel" v-if="activeApp">
      <div class="panel-heading">
        <div>
          <h2>{{ activeApp.name }}</h2>
          <div class="attribute-line">
            <code>{{ activeApp.code }}</code>
            <span
              class="status-pill"
              :class="activeApp.status === 'DISABLED' ? 'inactive' : 'positive'"
            >
              {{ activeApp.status === 'DISABLED' ? '已停用' : '已启用' }}
            </span>
          </div>
        </div>
        <div class="catalog-actions">
          <ActionButton permission="application:edit" @click="openApp(true)">编辑应用</ActionButton>

          <ActionButton
            permission="application:status"
            @click="changeResource('应用', activeApp.id, activeApp.status, activeApp.name)"
          >
            {{ activeApp.status === 'DISABLED' ? '启用应用' : '停用应用' }}
          </ActionButton>
          <ActionButton
            permission="application:delete"
            type="danger"
            @click="changeResource('应用', activeApp.id, activeApp.status, activeApp.name, true)"
          >
            删除应用
          </ActionButton>

          <ActionButton
            v-if="tab === 'permissions'"
            permission="permission:create"
            type="primary"
            @click="openPermission()"
          >
            <el-icon><Plus /></el-icon>
            新增权限
          </ActionButton>
        </div>
      </div>
      <template v-if="tab === 'permissions'">
        <el-table
          :data="visiblePermissions"
          :row-class-name="permissionRowClass"
          empty-text="此应用尚无权限。"
        >
          <el-table-column label="权限名称" min-width="160">
            <template #default="{ row }">
              <div v-if="row.type === 'MENU'" class="menu-heading">
                <button
                  v-if="hasButtons(row.id)"
                  type="button"
                  class="menu-toggle"
                  :aria-expanded="!collapsedMenus.has(row.id)"
                  :aria-label="`${collapsedMenus.has(row.id) ? '展开' : '收起'}${row.name}`"
                  @click="toggleMenu(row.id)"
                >
                  <el-icon :class="{ expanded: !collapsedMenus.has(row.id) }">
                    <ArrowRight />
                  </el-icon>
                </button>
                <span v-else class="menu-toggle-spacer" />
                <span>{{ row.name }}</span>
              </div>
              <span v-else-if="row.parentId === null" class="login-permission-name">
                {{ row.name }}
              </span>
              <span v-else class="child-name">{{ row.name }}</span>
            </template>
          </el-table-column>
          <el-table-column label="类型" width="85">
            <template #default="{ row }">
              <el-tag type="info">
                {{ row.type === 'MENU' ? '菜单' : '按钮' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="权限标识" min-width="160">
            <template #default="{ row }">
              <code class="permission-code">{{ row.code }}</code>
            </template>
          </el-table-column>
          <el-table-column label="关联接口" width="110">
            <template #default="{ row }">
              <el-button text type="primary" @click="showLinks(row)">
                {{ row.apiIds.length }} 个接口
              </el-button>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="86">
            <template #default="{ row }">
              <span
                class="status-pill"
                :class="row.status === 'DISABLED' ? 'inactive' : 'positive'"
              >
                {{ row.status === 'DISABLED' ? '已停用' : '已启用' }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="170" align="right">
            <template #default="{ row }">
              <ActionButton
                permission="permission:edit"
                type="primary"
                text
                @click="openPermission(row.id)"
              >
                编辑
              </ActionButton>
              <ActionButton
                permission="permission:status"
                text
                type="primary"
                @click="changeResource('权限', row.id, row.status, row.name)"
              >
                {{ row.status === 'DISABLED' ? '启用' : '停用' }}
              </ActionButton>
              <ActionButton
                permission="permission:delete"
                text
                type="danger"
                @click="changeResource('权限', row.id, row.status, row.name, true)"
              >
                删除
              </ActionButton>
            </template>
          </el-table-column>
        </el-table>
        <div class="panel-foot muted">共 {{ permissions.length }} 项权限</div>
      </template>
      <template v-else>
        <div class="panel-heading section-divider">
          <h3>已登记接口</h3>
          <ActionButton type="primary" permission="api:manage" @click="openApi()">
            登记接口
          </ActionButton>
        </div>
        <div class="list-filters">
          <input v-model="filter.keyword" placeholder="搜索接口标识或路径" aria-label="搜索接口" />
          <select v-model="filter.method" aria-label="请求方法筛选">
            <option value="">全部方法</option>
            <option v-for="method in methods" :key="method">{{ method }}</option>
          </select>
          <select v-model="filter.permissionId" aria-label="关联权限筛选">
            <option :value="0">全部权限</option>
            <option v-for="p in permissions" :key="p.id" :value="p.id">{{ p.name }}</option>
          </select>
        </div>
        <el-table :data="filteredApis" empty-text="没有匹配的接口登记。">
          <el-table-column prop="operationId" label="接口标识" min-width="160" />
          <el-table-column label="方法与路径" min-width="230">
            <template #default="{ row }">
              <span class="status-pill http-method">{{ row.httpMethod }}</span>
              <code class="permission-code">{{ row.path }}</code>
            </template>
          </el-table-column>
          <el-table-column label="关联权限" min-width="150">
            <template #default="{ row }">
              {{ row.permissionIds.map(permissionName).join('、') || '未关联' }}
            </template>
          </el-table-column>
          <el-table-column label="操作" width="140">
            <template #default="{ row }">
              <ActionButton text permission="api:manage" type="primary" @click="openApi(row)">
                编辑
              </ActionButton>
              <ActionButton
                text
                permission="api:manage"
                type="danger"
                :disabled="row.permissionIds.length > 0"
                :title="row.permissionIds.length ? '请先编辑接口解除关联' : ''"
                @click="removeApi(row)"
              >
                删除
              </ActionButton>
            </template>
          </el-table-column>
        </el-table>
      </template>
    </section>
  </div>
  <el-dialog
    :model-value="!!linkedPermission"
    title="关联接口"
    width="620px"
    @close="linkedPermission = undefined"
  >
    <template v-if="linkedPermission">
      <h3>{{ linkedPermission.name }}</h3>

      <div v-for="endpoint in linkedApis" :key="endpoint.id" class="authorization-endpoint">
        <span class="status-pill http-method">{{ endpoint.httpMethod }}</span>
        <code>{{ endpoint.path }} · {{ endpoint.operationId }}</code>
      </div>
      <p v-if="!linkedApis.length" class="empty-note">暂未关联接口</p>
    </template>
    <template #footer><el-button @click="linkedPermission = undefined">关闭</el-button></template>
  </el-dialog>
  <el-dialog
    :model-value="!!dialog"
    :title="
      dialog === 'app'
        ? editingId
          ? '编辑应用'
          : '新增应用'
        : dialog === 'permission'
          ? editingId
            ? '编辑权限'
            : '新增权限'
          : editingId
            ? '编辑接口'
            : '登记接口'
    "
    :width="dialog === 'permission' ? '820px' : '490px'"
    :close-on-click-modal="false"
    :close-on-press-escape="!formBusy"
    :before-close="
      (done: () => void) => {
        if (!formBusy) {
          dialog = ''
          done()
        }
      }
    "
  >
    <form id="application-edit-form" @submit.prevent="save">
      <TaskError :message="formError" />
      <fieldset :disabled="formBusy" class="plain-fieldset form-stack">
        <template v-if="dialog === 'app'">
          <label for="app-name">应用名称</label>
          <input id="app-name" v-model="appForm.name" required maxlength="64" />
          <label for="app-code">接入标识</label>
          <input
            id="app-code"
            v-model="appForm.code"
            :disabled="!!editingId"
            maxlength="64"
            pattern="[a-z][a-z0-9\-]*"
            required
            placeholder="例如 course-system"
          />
        </template>
        <template v-else-if="dialog === 'permission'">
          <div class="form-grid">
            <label>
              权限类型
              <select v-model="permissionForm.type">
                <option value="MENU">菜单</option>
                <option value="BUTTON">按钮</option>
              </select>
            </label>
            <label>
              权限名称
              <input
                v-model="permissionForm.name"
                required
                maxlength="24"
                placeholder="例如 课程管理"
              />
            </label>
            <label v-if="permissionForm.type === 'BUTTON'">
              所属菜单
              <select v-model="permissionForm.parentId">
                <option :value="null">无（独立按钮）</option>
                <option v-for="menu in menus" :key="menu.id" :value="menu.id">
                  {{ menu.name }}
                </option>
              </select>
            </label>
            <label>
              权限标识
              <input
                v-model="permissionForm.code"
                required
                maxlength="96"
                pattern="(?![.]{1,2}$)[A-Za-z0-9._:\-]+"
                placeholder="例如 course:delete"
              />
              <small class="muted">
                登录权使用独立按钮
                <code>application:login</code>
                。
              </small>
            </label>
          </div>

          <section class="detail-section">
            <div class="section-heading">
              <h3>关联接口</h3>
              <ActionButton permission="api:manage" @click="addInlineApi">添加接口</ActionButton>
            </div>
            <p v-if="inlineApis.length" class="muted">
              保存时先登记新接口。如果权限保存失败，已登记的接口会保留在 API 接口清单中。
            </p>
            <div class="api-link-picker">
              <select v-model="linkedApiId" aria-label="选择已登记的接口">
                <option :value="undefined">选择本应用已登记的接口</option>
                <option v-for="record in remainingApis" :key="record.id" :value="record.id">
                  {{ record.operationId }} · {{ record.httpMethod }} {{ record.path }}
                </option>
              </select>
              <el-button :disabled="linkedApiId === undefined" @click="linkExisting">
                关联已有接口
              </el-button>
            </div>
            <div
              v-for="record in registry.filter((option) =>
                permissionForm.apiIds.includes(option.id),
              )"
              :key="record.id"
              class="authorization-line authorization-role"
            >
              <div>
                <strong>{{ record.operationId }}</strong>
                <div class="authorization-endpoint">
                  <span class="status-pill http-method">{{ record.httpMethod }}</span>
                  <code>{{ record.path }}</code>
                </div>
              </div>
              <el-button
                text
                type="primary"
                @click="
                  permissionForm.apiIds = permissionForm.apiIds.filter((id) => id !== record.id)
                "
              >
                移除
              </el-button>
            </div>
            <div v-for="record in inlineApis" :key="record.key" class="inline-api-editor">
              <label>
                接口标识（operationId）
                <input
                  v-model="record.operationId"
                  required
                  maxlength="128"
                  pattern="(?![.]{1,2}$)[A-Za-z0-9._:\-]+"
                />
              </label>
              <label>
                请求方法
                <select v-model="record.httpMethod">
                  <option v-for="method in methods" :key="method">
                    {{ method }}
                  </option>
                </select>
              </label>
              <label>
                请求路径
                <input
                  v-model="record.path"
                  required
                  maxlength="512"
                  pattern="/[^?#\s]*"
                  placeholder="例如 /courses/{courseId}"
                />
              </label>
              <el-button
                text
                type="primary"
                @click="inlineApis = inlineApis.filter((item) => item.key !== record.key)"
              >
                移除
              </el-button>
            </div>
            <p v-if="!permissionForm.apiIds.length && !inlineApis.length" class="empty-note">
              暂未关联接口
            </p>
          </section>
        </template>
        <template v-else-if="dialog === 'api'">
          <label for="api-operation">接口标识（operationId）</label>
          <input
            id="api-operation"
            v-model="apiForm.operationId"
            required
            maxlength="128"
            pattern="(?![.]{1,2}$)[A-Za-z0-9._:\-]+"
            placeholder="operationId，例如 createCourse"
          />
          <label for="api-method">请求方法</label>
          <select id="api-method" v-model="apiForm.httpMethod">
            <option v-for="method in methods" :key="method">
              {{ method }}
            </option>
          </select>
          <label for="api-path">请求路径</label>
          <input
            id="api-path"
            v-model="apiForm.path"
            required
            maxlength="512"
            pattern="/[^?#\s]*"
            placeholder="例如 /courses/{courseId}"
          />
          <strong>关联权限</strong>
          <div class="choice-list">
            <label v-for="p in permissions" :key="p.id">
              <input type="checkbox" v-model="apiForm.permissionIds" :value="p.id" />
              {{ p.name }}
              <code>{{ p.code }}</code>
            </label>
            <span v-if="!permissions.length" class="muted">此应用暂无权限</span>
          </div>
        </template>
      </fieldset>
    </form>
    <template #footer>
      <div class="dialog-actions">
        <el-button :disabled="formBusy" @click="dialog = ''">取消</el-button>
        <el-button
          type="primary"
          native-type="submit"
          form="application-edit-form"
          :loading="formBusy"
        >
          {{ dialog === 'app' ? '保存应用' : dialog === 'permission' ? '保存权限' : '保存接口' }}
        </el-button>
      </div>
    </template>
  </el-dialog>
</template>
