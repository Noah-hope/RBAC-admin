<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { Plus, ArrowRight } from '@element-plus/icons-vue'
import { api } from '../api'
import type {
  Application,
  ApiInput,
  ApiRecord,
  PermissionDetails,
  PermissionTree,
  Status,
} from '../api/types'
import { useTask, confirmAction } from '../composables/useTask'
import { useSession } from '../stores/session'
import { useUi } from '../stores/ui'
import ActionButton from '../components/ActionButton.vue'
import TaskError from '../components/TaskError.vue'
const session = useSession(),
  ui = useUi(),
  { busy, error, run } = useTask()
const { busy: formBusy, error: formError, run: runForm } = useTask()
const apps = ref<Application[]>([]),
  appId = ref<number>(),
  tab = ref('permissions')
const tree = ref<PermissionTree>(),
  registry = ref<ApiRecord[]>([])
const activeApp = computed(() => apps.value.find((a) => a.id === appId.value))
const permissions = computed(() => [
  ...(tree.value?.loginPermission ? [{ ...tree.value.loginPermission, type: 'LOGIN' }] : []),
  ...(tree.value?.menus ?? []).flatMap((menu) => [
    { ...menu, type: 'MENU', parentId: null },
    ...menu.buttons.map((p) => ({ ...p, type: 'BUTTON', parentId: menu.id })),
  ]),
])
const collapsedMenus = ref(new Set<number>())
const visiblePermissions = computed(() =>
  permissions.value.filter((p) => p.parentId === null || !collapsedMenus.value.has(p.parentId)),
)
function toggleMenu(id: number) {
  if (collapsedMenus.value.has(id)) collapsedMenus.value.delete(id)
  else collapsedMenus.value.add(id)
}
function hasButtons(id: number) {
  return tree.value?.menus.some((menu) => menu.id === id && menu.buttons.length > 0)
}
function permissionRowClass({ row }: { row: { type: string } }) {
  return row.type === 'MENU' ? 'catalog-menu' : 'catalog-button'
}
const dialog = ref<'app' | 'permission' | 'api' | ''>(''),
  editingId = ref<number>()
const appForm = reactive({ name: '', code: '' })
const permissionForm = reactive<{
  name: string
  code: string
  type: 'MENU' | 'BUTTON'
  parentId: number | null
  apiIds: number[]
}>({ name: '', code: '', type: 'MENU', parentId: null, apiIds: [] })
const apiForm = reactive({ operationId: '', httpMethod: 'GET', path: '' })
const apiOptions = ref<ApiRecord[]>([])
const linkedApiId = ref<number>()
const inlineApis = ref<(ApiInput & { key: number })[]>([])
let draftKey = 0
const linkedPermission = ref<PermissionDetails>()
const remainingApis = computed(() =>
  apiOptions.value.filter((record) => !permissionForm.apiIds.includes(record.id)),
)
function addInlineApi() {
  inlineApis.value.push({ key: draftKey++, operationId: '', httpMethod: 'GET', path: '' })
}
function linkExisting() {
  if (linkedApiId.value === undefined) return
  permissionForm.apiIds.push(linkedApiId.value)
  linkedApiId.value = undefined
}
async function showLinks(id: number) {
  await run(async () => {
    linkedPermission.value = await api.permission(appId.value!, id)
  })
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
  const message = remove ? `确定删除「${name}」？` : `系统将进行检查，检查通过后允许${verb}。`
  if (!(await confirmAction(message, title, title))) return
  await run(async () => {
    if (kind === '应用') {
      if (remove) await api.deleteApplication(id)
      else await api.setApplicationStatus(id, next)
    } else if (remove) await api.deletePermission(appId.value!, id)
    else await api.setPermissionStatus(appId.value!, id, next)
  })
  if (!error.value) {
    await load()
    await run(() => session.refresh())
  }
}
async function selectedData() {
  tree.value = undefined
  registry.value = []
  if (!appId.value) return
  const id = appId.value
  const [loaded, apis] = await Promise.all([
    api.permissionTree(id),
    session.has('api:manage') ? api.allApis(id) : Promise.resolve([]),
  ])
  if (id === appId.value) {
    tree.value = loaded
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
  collapsedMenus.value.clear()
  await run(selectedData)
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
    if (details?.type === 'LOGIN') {
      linkedPermission.value = details
      return
    }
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
            apiIds: details.apis.map((a) => a.id),
          }
        : { name: '', code: '', type: 'MENU', parentId: null, apiIds: [] },
    )
    apiOptions.value = session.has('api:manage')
      ? await api.allApis(appId.value!)
      : (details?.apis ?? [])
    formError.value = ''
    dialog.value = 'permission'
  })
}
function openApi(record?: ApiRecord) {
  editingId.value = record?.id
  Object.assign(
    apiForm,
    record
      ? { operationId: record.operationId, httpMethod: record.httpMethod, path: record.path }
      : { operationId: '', httpMethod: 'GET', path: '' },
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
        appForm.code || undefined,
      )
      appId.value = saved.id
    } else if (dialog.value === 'permission') {
      while (inlineApis.value.length) {
        const { operationId, httpMethod, path } = inlineApis.value[0]!
        const record = await api.saveApi(appId.value!, undefined, { operationId, httpMethod, path })
        apiOptions.value.push(record)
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
  if (
    !(await confirmAction(
      `删除「${record.operationId}」登记，并解除 ${record.permissionIds.length} 项权限关联。后续该接口权限检查将返回拒绝。`,
      '删除接口登记',
    ))
  )
    return
  await run(async () => {
    await api.deleteApi(appId.value!, record.id)
    await selectedData()
  }, '接口登记已删除')
}
function selectTab(value: string) {
  if (value === 'apis' && !session.has('api:manage')) ui.askAccess('api:manage')
  else tab.value = value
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
      @click="selectTab('permissions')"
    >
      权限目录
    </button>
    <button
      type="button"
      role="tab"
      :aria-selected="tab === 'apis'"
      :class="{ active: tab === 'apis' }"
      @click="selectTab('apis')"
    >
      API 接口清单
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
          <ActionButton permission="application:update" @click="openApp(true)">
            编辑应用
          </ActionButton>
          <template v-if="activeApp.code !== 'permission-center'">
            <ActionButton
              permission="application:update"
              @click="changeResource('应用', activeApp.id, activeApp.status, activeApp.name)"
            >
              {{ activeApp.status === 'DISABLED' ? '启用应用' : '停用应用' }}
            </ActionButton>
            <ActionButton
              permission="application:update"
              type="danger"
              @click="changeResource('应用', activeApp.id, activeApp.status, activeApp.name, true)"
            >
              删除应用
            </ActionButton>
          </template>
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
          empty-text="此应用尚无权限，请先登记菜单。"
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
              <span v-else-if="row.type === 'LOGIN'" class="login-permission-name">
                {{ row.name }}
              </span>
              <span v-else class="child-name">{{ row.name }}</span>
            </template>
          </el-table-column>
          <el-table-column label="类型" width="85">
            <template #default="{ row }">
              <el-tag type="info">
                {{ row.type === 'LOGIN' ? '登录权' : row.type === 'MENU' ? '菜单' : '按钮' }}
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
              <el-button text type="primary" @click="showLinks(row.id)">
                {{
                  row.type === 'LOGIN'
                    ? '统一登录'
                    : session.has('api:manage')
                      ? registry.filter((a) => a.permissionIds.includes(row.id)).length + ' 个接口'
                      : '查看关联'
                }}
              </el-button>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="86">
            <template #default="{ row }">
              <span
                class="status-pill"
                :class="
                  row.status === 'DISABLED' || row.available === false ? 'inactive' : 'positive'
                "
              >
                {{
                  row.status === 'DISABLED'
                    ? '已停用'
                    : row.available === false
                      ? '未生效'
                      : '已启用'
                }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="170" align="right">
            <template #default="{ row }">
              <template v-if="row.type !== 'LOGIN'">
                <ActionButton
                  permission="permission:update"
                  type="primary"
                  text
                  @click="openPermission(row.id)"
                >
                  编辑
                </ActionButton>
                <ActionButton
                  permission="permission:update"
                  text
                  type="primary"
                  @click="changeResource('权限', row.id, row.status, row.name)"
                >
                  {{ row.status === 'DISABLED' ? '启用' : '停用' }}
                </ActionButton>
                <ActionButton
                  permission="permission:update"
                  text
                  type="danger"
                  @click="changeResource('权限', row.id, row.status, row.name, true)"
                >
                  删除
                </ActionButton>
              </template>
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
        <el-table :data="registry" empty-text="没有匹配的接口登记。">
          <el-table-column prop="operationId" label="接口标识" min-width="160" />
          <el-table-column label="方法与路径" min-width="230">
            <template #default="{ row }">
              <span class="status-pill http-method">{{ row.httpMethod }}</span>
              <code class="permission-code">{{ row.path }}</code>
            </template>
          </el-table-column>
          <el-table-column label="关联权限" width="100">
            <template #default="{ row }">{{ row.permissionIds.length }}</template>
          </el-table-column>
          <el-table-column label="操作" width="140">
            <template #default="{ row }">
              <ActionButton text permission="api:manage" type="primary" @click="openApi(row)">
                编辑
              </ActionButton>
              <ActionButton text permission="api:manage" type="danger" @click="removeApi(row)">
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
      <div v-if="linkedPermission.loginEndpoint" class="authorization-endpoint">
        <span class="status-pill http-method">{{ linkedPermission.loginEndpoint.httpMethod }}</span>
        <code>{{ linkedPermission.loginEndpoint.path }}</code>
      </div>
      <div
        v-for="endpoint in linkedPermission.apis"
        :key="endpoint.id"
        class="authorization-endpoint"
      >
        <span class="status-pill http-method">{{ endpoint.httpMethod }}</span>
        <code>{{ endpoint.path }}</code>
      </div>
      <p v-if="!linkedPermission.loginEndpoint && !linkedPermission.apis.length" class="empty-note">
        暂未关联接口
      </p>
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
          <input id="app-name" v-model="appForm.name" required maxlength="24" />
          <label for="app-code">接入标识</label>
          <input
            id="app-code"
            v-model="appForm.code"
            :disabled="!!editingId"
            maxlength="64"
            pattern="[a-z][a-z0-9_\-]*"
            placeholder="省略时由系统生成"
          />
        </template>
        <template v-else-if="dialog === 'permission'">
          <div class="form-grid">
            <label v-if="!editingId">
              权限类型
              <select v-model="permissionForm.type">
                <option value="MENU">菜单</option>
                <option value="BUTTON" :disabled="!tree?.menus.length">按钮</option>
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
            <label v-if="permissionForm.type === 'BUTTON' && !editingId">
              所属菜单
              <select v-model="permissionForm.parentId" required>
                <option :value="null">请选择菜单</option>
                <option v-for="menu in tree?.menus" :key="menu.id" :value="menu.id">
                  {{ menu.name }}
                </option>
              </select>
            </label>
            <label>
              权限标识
              <input
                v-model="permissionForm.code"
                required
                maxlength="64"
                pattern="(?:[^:\s]+:[^:\s]+|[A-Z][A-Z0-9]*)"
                placeholder="例如 course:delete"
              />
              <small class="muted">
                格式为
                <code>资源:操作</code>
                。
              </small>
            </label>
          </div>

          <section class="detail-section">
            <div class="section-heading">
              <h3>关联接口</h3>
              <ActionButton
                v-if="session.has('api:manage')"
                permission="api:manage"
                @click="addInlineApi"
              >
                添加接口
              </ActionButton>
            </div>
            <div v-if="session.has('api:manage')" class="api-link-picker">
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
              v-for="record in apiOptions.filter((option) =>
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
                <input v-model="record.operationId" required maxlength="128" pattern="\S+" />
              </label>
              <label>
                请求方法
                <select v-model="record.httpMethod">
                  <option
                    v-for="method in ['GET', 'POST', 'PUT', 'PATCH', 'DELETE', 'HEAD', 'OPTIONS']"
                    :key="method"
                  >
                    {{ method }}
                  </option>
                </select>
              </label>
              <label>
                请求路径
                <input
                  v-model="record.path"
                  required
                  maxlength="255"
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
            pattern="\S+"
            placeholder="operationId，例如 createCourse"
          />
          <label for="api-method">请求方法</label>
          <select id="api-method" v-model="apiForm.httpMethod">
            <option
              v-for="method in ['GET', 'POST', 'PUT', 'PATCH', 'DELETE', 'HEAD', 'OPTIONS']"
              :key="method"
            >
              {{ method }}
            </option>
          </select>
          <label for="api-path">请求路径</label>
          <input
            id="api-path"
            v-model="apiForm.path"
            required
            maxlength="255"
            pattern="/[^?#\s]*"
            placeholder="例如 /courses/{courseId}"
          />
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
