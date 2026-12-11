<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { Plus } from '@element-plus/icons-vue'
import { api } from '../api'
import type {
  Catalog,
  ConstraintDetail,
  ConstraintInput,
  ConstraintMember,
  ConstraintRelation,
  ConstraintSummary,
  ConstraintType,
  Page,
  RoleSummary,
} from '../api/types'
import { confirmAction, useTask } from '../composables/useTask'
import TaskError from '../components/TaskError.vue'

const types: Record<ConstraintType, string> = {
  CARDINALITY: '基数约束',
  MUTUAL_EXCLUSION: '互斥约束',
  CO_OCCURRENCE: '共现约束',
}
const relations: Record<ConstraintRelation, string> = {
  USER_ROLE: '用户与角色',
  ROLE_PERMISSION: '角色与权限',
}
const type = ref<ConstraintType>('CARDINALITY')
const rows = ref<Page<ConstraintSummary>>({ items: [], page: 1, pageSize: 20, total: 0 })
const page = ref(1)
const holderPage = ref(1)
const detail = ref<ConstraintDetail>()
const editing = ref(false)
const editingId = ref<number>()
const selected = ref<number[]>([])
const single = ref<number>()
const dependent = ref<number>()
const form = reactive({
  name: '',
  relation: 'USER_ROLE' as ConstraintRelation,
  enabled: true,
  limit: 1,
})
const roles = ref<RoleSummary[]>([])
const catalog = ref<Catalog>({ applications: [] })
const { busy, error, run } = useTask()
const { busy: saving, error: formError, run: saveTask } = useTask()
const isQuota = computed(() => type.value === 'CARDINALITY')
const isCooccurrence = computed(() => type.value === 'CO_OCCURRENCE')
const title = computed(() => types[type.value])
const memberCount = computed(() =>
  isQuota.value ? Number(single.value !== undefined) : selected.value.length,
)
const minimumMembers = computed(() => (type.value === 'MUTUAL_EXCLUSION' ? 2 : 1))
const canSave = computed(
  () =>
    Boolean(form.name) &&
    memberCount.value >= minimumMembers.value &&
    (!isCooccurrence.value || dependent.value !== undefined),
)
const objectName = computed(() => (form.relation === 'USER_ROLE' ? '角色' : '权限'))
const usageUnit = (rule: ConstraintDetail) => (rule.relation === 'USER_ROLE' ? '名用户' : '个角色')
const memberName = (member: ConstraintMember) =>
  member.applicationName ? `${member.applicationName} / ${member.name}` : member.name
const permissionGroups = computed(() =>
  catalog.value.applications.map((app) => {
    const names = new Map(app.permissions.map((permission) => [permission.id, permission.name]))
    return {
      id: app.id,
      name: app.name,
      permissions: app.permissions.map((permission) => {
        const parentName = permission.parentId === null ? undefined : names.get(permission.parentId)
        return {
          id: permission.id,
          name: parentName ? `${parentName} / ${permission.name}` : permission.name,
        }
      }),
    }
  }),
)

function summary(relation: ConstraintRelation, ruleType: ConstraintType, limit?: number) {
  const name = relation === 'USER_ROLE' ? '角色' : '权限'
  if (ruleType === 'CARDINALITY') {
    return relation === 'USER_ROLE'
      ? `最多 ${limit} 名用户有效拥有该角色，计入直接分配和继承。`
      : `该权限最多直接配置给 ${limit} 个角色。`
  }
  const holder = relation === 'USER_ROLE' ? '同一用户' : '同一角色'
  return `${holder}最多拥有组内一项${name}。`
}
async function load() {
  const selectedType = type.value
  const selectedPage = page.value
  await run(async () => {
    const result = await api.constraints({ type: selectedType, page: selectedPage })
    if (selectedType === type.value && selectedPage === page.value) rows.value = result
  })
}
function selectType(value: ConstraintType) {
  if (value === type.value) return
  type.value = value
  page.value = 1
  rows.value = { items: [], page: 1, pageSize: rows.value.pageSize, total: 0 }
  void load()
}
async function showDetails(id: number, nextPage = 1) {
  await run(async () => {
    detail.value = await api.constraint(id, nextPage)
    holderPage.value = nextPage
  })
}
async function open(rule?: ConstraintSummary) {
  await run(async () => {
    const [record, choices, permissions] = await Promise.all([
      rule ? api.constraint(rule.id) : Promise.resolve(undefined),
      api.allRoles(),
      api.catalog(),
    ])
    roles.value = choices
    catalog.value = permissions
    editingId.value = record?.id
    Object.assign(form, {
      name: record?.name ?? '',
      relation: record?.relation ?? 'USER_ROLE',
      enabled: record?.status !== 'DISABLED',
      limit: record?.usage?.limit ?? 1,
    })
    const members = record?.members ?? []
    // 旧版共现成员组没有方向，编辑时由管理员指定依赖项和前置项。
    const editableMembers = isCooccurrence.value ? (record?.prerequisiteMembers ?? []) : members
    selected.value = editableMembers.map((member) => member.id)
    single.value = isQuota.value ? members[0]?.id : undefined
    dependent.value = record?.dependentMember?.id
    formError.value = ''
    editing.value = true
  })
}
function clearMembers() {
  single.value = undefined
  dependent.value = undefined
  selected.value = []
}
function excludeDependent() {
  selected.value = selected.value.filter((id) => id !== dependent.value)
}
async function save() {
  if (!canSave.value) return
  const common: Pick<ConstraintInput, 'name' | 'relation' | 'status'> = {
    name: form.name,
    relation: form.relation,
    status: form.enabled ? 'ACTIVE' : 'DISABLED',
  }
  let input: ConstraintInput
  switch (type.value) {
    case 'CARDINALITY':
      if (single.value === undefined) return
      input = { ...common, type: type.value, memberIds: [single.value], limit: form.limit }
      break
    case 'MUTUAL_EXCLUSION':
      input = { ...common, type: type.value, memberIds: selected.value }
      break
    case 'CO_OCCURRENCE':
      if (dependent.value === undefined) return
      input = {
        ...common,
        type: type.value,
        dependentMemberId: dependent.value,
        prerequisiteMemberIds: selected.value,
      }
      break
  }
  const result = await saveTask(() => api.saveConstraint(editingId.value, input))
  if (result) {
    editing.value = false
    await load()
  }
}
async function change(rule: ConstraintSummary, operation: 'status' | 'delete') {
  const status = rule.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  const label = operation === 'delete' ? '删除约束' : status === 'ACTIVE' ? '启用约束' : '停用约束'
  const message =
    operation === 'delete'
      ? `确定删除「${rule.name}」？`
      : status === 'ACTIVE'
        ? '系统将进行检查，检查通过后允许启用。'
        : '停用后停止校验这条规则。'
  if (!(await confirmAction(message, label, label))) return
  await run(async () => {
    if (operation === 'delete') await api.deleteConstraint(rule.id)
    else await api.setConstraintStatus(rule.id, status)
  })
  if (!error.value) {
    if (operation === 'delete' && rows.value.items.length === 1 && page.value > 1) page.value--
    await load()
  }
}
onMounted(load)
</script>

<template>
  <div class="page-head">
    <h1>约束管理</h1>
    <el-button type="primary" @click="open()">
      <el-icon><Plus /></el-icon>
      新增{{ title }}
    </el-button>
  </div>
  <TaskError :message="error" />
  <div class="toolbar-tabs" role="group" aria-label="约束类型">
    <button
      v-for="(label, value) in types"
      :key="value"
      :class="{ active: type === value }"
      :aria-pressed="type === value"
      @click="selectType(value)"
    >
      {{ label }}
    </button>
  </div>
  <section class="panel" :aria-label="title + '列表'" v-loading="busy">
    <el-table :data="rows.items" :empty-text="'暂无' + title + '。'">
      <el-table-column label="约束名称" min-width="210">
        <template #default="{ row }">
          <strong>{{ row.name }}</strong>
        </template>
      </el-table-column>
      <el-table-column label="适用关系" min-width="135">
        <template #default="{ row }">{{ relations[row.relation as ConstraintRelation] }}</template>
      </el-table-column>
      <el-table-column label="状态" min-width="90">
        <template #default="{ row }">
          <span class="status-pill" :class="row.status === 'ACTIVE' ? 'positive' : 'inactive'">
            {{ row.status === 'ACTIVE' ? '已启用' : '已停用' }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="240" align="right">
        <template #default="{ row }">
          <el-button text type="primary" @click="showDetails(row.id)">详情</el-button>
          <el-button text type="primary" @click="open(row)">编辑</el-button>
          <el-button text type="primary" @click="change(row, 'status')">
            {{ row.status === 'ACTIVE' ? '停用' : '启用' }}
          </el-button>
          <el-button text type="danger" @click="change(row, 'delete')">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
    <div class="pagination">
      <span class="muted">共 {{ rows.total }} 条约束</span>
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

  <el-dialog :model-value="!!detail" title="约束详情" width="650px" @close="detail = undefined">
    <template v-if="detail">
      <div class="detail-heading">
        <h3>{{ detail.name }}</h3>
        <span class="status-pill">{{ types[detail.type] }}</span>
        <span class="status-pill" :class="detail.status === 'ACTIVE' ? 'positive' : 'inactive'">
          {{ detail.status === 'ACTIVE' ? '已启用' : '已停用' }}
        </span>
      </div>
      <p v-if="detail.type !== 'CO_OCCURRENCE'" class="muted">
        {{ summary(detail.relation, detail.type, detail.usage?.limit) }}
      </p>
      <section class="detail-section">
        <h3>适用关系</h3>
        <p>{{ relations[detail.relation] }}</p>
        <template v-if="detail.type === 'CO_OCCURRENCE' && detail.dependentMember">
          <h3>依赖项</h3>
          <p>{{ memberName(detail.dependentMember) }}</p>
          <h3>前置项</h3>
          <div class="tag-list">
            <span v-for="member in detail.prerequisiteMembers" :key="member.id" class="status-pill">
              {{ memberName(member) }}
            </span>
          </div>
        </template>
        <template v-else>
          <h3>{{ detail.usage ? '约束对象' : '组内成员' }}</h3>
          <div class="tag-list">
            <span v-for="member in detail.members" :key="member.id" class="status-pill">
              {{ memberName(member) }}
            </span>
          </div>
        </template>
      </section>
      <section v-if="detail.usage" class="detail-section">
        <h3>名额使用情况</h3>
        <p>
          已占 {{ detail.usage.used }} / {{ detail.usage.limit }} {{ usageUnit(detail) }}
          <span v-if="detail.usage.used > detail.usage.limit" class="status-pill warning">
            超过上限
          </span>
        </p>
        <h3>占用名额的{{ detail.relation === 'USER_ROLE' ? '用户' : '角色' }}</h3>
        <div class="tag-list">
          <span v-for="holder in detail.usage.holders.items" :key="holder.id" class="status-pill">
            {{ holder.name }}
          </span>
          <span v-if="!detail.usage.used" class="muted">暂无</span>
        </div>
        <el-pagination
          v-if="detail.usage.holders.total > detail.usage.holders.pageSize"
          v-model:current-page="holderPage"
          :page-size="detail.usage.holders.pageSize"
          :total="detail.usage.holders.total"
          layout="prev, pager, next"
          @current-change="showDetails(detail!.id, $event)"
        />
      </section>
    </template>
    <template #footer><el-button @click="detail = undefined">关闭</el-button></template>
  </el-dialog>

  <el-dialog
    v-model="editing"
    :title="(editingId ? '编辑' : '新增') + title"
    width="960px"
    :close-on-click-modal="false"
    :close-on-press-escape="!saving"
    :show-close="!saving"
  >
    <form id="constraint-form" class="form-stack" @submit.prevent="save">
      <TaskError :message="formError" />
      <fieldset class="plain-fieldset form-stack" :disabled="saving">
        <label>
          约束名称
          <input v-model.trim="form.name" maxlength="24" required />
        </label>
        <div class="form-grid">
          <label>
            约束关系
            <select id="constraint-relation" v-model="form.relation" @change="clearMembers">
              <option v-for="(label, value) in relations" :key="value" :value="value">
                {{ label }}
              </option>
            </select>
          </label>
          <label v-if="isQuota">
            {{ form.relation === 'USER_ROLE' ? '有效角色人数上限' : '直接配置角色数上限' }}
            <input v-model.number="form.limit" type="number" min="0" max="2147483647" required />
          </label>
        </div>
        <label class="inline-check">
          <input v-model="form.enabled" type="checkbox" />
          启用规则
        </label>
        <!-- 拥有依赖项时须满足全部前置项，前置项可单独拥有。 -->
        <label v-if="isCooccurrence" for="constraint-dependent">
          依赖项
          <select id="constraint-dependent" v-model="dependent" required @change="excludeDependent">
            <option :value="undefined">{{ '请选择' + objectName }}</option>
            <template v-if="form.relation === 'USER_ROLE'">
              <option v-for="role in roles" :key="role.id" :value="role.id">{{ role.name }}</option>
            </template>
            <template v-else>
              <optgroup v-for="app in permissionGroups" :key="app.id" :label="app.name">
                <option
                  v-for="permission in app.permissions"
                  :key="permission.id"
                  :value="permission.id"
                >
                  {{ permission.name }}
                </option>
              </optgroup>
            </template>
          </select>
        </label>
        <section>
          <div class="section-heading">
            <h3 id="constraint-members-title">
              {{ isCooccurrence ? '前置项' : (isQuota ? '选择一个' : '选择一组') + objectName }}
            </h3>
            <span class="muted" aria-live="polite">
              已选 {{ memberCount }} 项{{
                memberCount < minimumMembers ? `，至少选 ${minimumMembers} 项` : ''
              }}
            </span>
          </div>
          <div class="constraint-members" role="group" aria-labelledby="constraint-members-title">
            <template v-if="form.relation === 'USER_ROLE'">
              <label v-for="role in roles" :key="role.id" class="prototype-choice">
                <input
                  v-if="isQuota"
                  type="radio"
                  name="constraint-member"
                  v-model="single"
                  :value="role.id"
                />
                <input
                  v-else
                  v-model="selected"
                  type="checkbox"
                  :value="role.id"
                  :disabled="role.id === dependent"
                />
                {{ role.name }}
              </label>
              <p v-if="!roles.length" class="empty-note">暂无业务角色。</p>
            </template>
            <template v-else>
              <details v-for="app in permissionGroups" :key="app.id" open>
                <summary>{{ app.name }}</summary>
                <label
                  v-for="permission in app.permissions"
                  :key="permission.id"
                  class="prototype-choice"
                >
                  <input
                    v-if="isQuota"
                    type="radio"
                    name="constraint-member"
                    v-model="single"
                    :value="permission.id"
                  />
                  <input
                    v-else
                    v-model="selected"
                    type="checkbox"
                    :value="permission.id"
                    :disabled="permission.id === dependent"
                  />
                  {{ permission.name }}
                </label>
              </details>
            </template>
          </div>
        </section>
        <p v-if="!isCooccurrence && memberCount >= minimumMembers" class="constraint-preview">
          {{ summary(form.relation, type, form.limit) }}
        </p>
      </fieldset>
    </form>
    <template #footer>
      <el-button :disabled="saving" @click="editing = false">取消</el-button>
      <el-button
        type="primary"
        native-type="submit"
        form="constraint-form"
        :loading="saving"
        :disabled="!canSave"
      >
        保存约束
      </el-button>
    </template>
  </el-dialog>
</template>
