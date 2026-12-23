<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { Plus, Search } from '@element-plus/icons-vue'
import { api, loadCatalog } from '../api'
import type { Constraint, ConstraintInput, Page, Role, TargetType } from '../api/types'
import { useSession } from '../stores/session'
import { useTask, confirmAction } from '../composables/useTask'
import ActionButton from '../components/ActionButton.vue'
import ConstraintError from '../components/ConstraintError.vue'
import ConstraintMembers from '../components/ConstraintMembers.vue'

const session = useSession()
const { busy, error, run } = useTask()
const { busy: saving, error: formError, run: runForm } = useTask()
const kinds = { CARDINALITY: '基数', MUTEX: '互斥', COOCCURRENCE: '共现' }
const targets = { UR: '用户与角色', RP: '角色与权限' }
const filters = reactive({ keyword: '', targetType: '', kind: '', status: '' })
const page = ref(1)
const rows = ref<Page<Constraint>>({ items: [], page: 1, pageSize: 20, total: 0 })
const roles = ref<Role[]>([])
const catalog = ref<Awaited<ReturnType<typeof loadCatalog>>>([])
const members = computed(() => ({
  UR: new Map(roles.value.map((r) => [r.id, r.name])),
  RP: new Map(
    catalog.value.flatMap((app) =>
      app.permissions.map((p) => [p.id, app.name + ' / ' + p.name] as const),
    ),
  ),
}))
const detail = ref<Constraint>()
const editing = ref(false)
const editingId = ref<number>()
const editor = ref<HTMLFormElement>()
const form = reactive({
  name: '',
  targetType: 'UR' as TargetType,
  kind: 'CARDINALITY' as Constraint['kind'],
  maxCount: 1,
  singleId: undefined as number | undefined,
  multipleIds: [] as number[],
})
const memberLabel = computed(() => (form.targetType === 'UR' ? '角色' : '权限'))
// 修改时立即清除旧提示，避免紧接着保存时把新的校验结果一起清掉。
watch(
  form,
  () => {
    formError.value = ''
  },
  { flush: 'sync' },
)
function label(target: TargetType, id: number) {
  return members.value[target].get(id) ?? (target === 'UR' ? '角色 #' : '权限 #') + id
}
function describe(rule: Constraint) {
  const name = (id: number) => label(rule.targetType, id)
  switch (rule.kind) {
    case 'CARDINALITY':
      return (
        name(rule.memberId) +
        ' · 上限 ' +
        rule.maxCount +
        (rule.targetType === 'UR' ? ' 人' : ' 个角色')
      )
    case 'MUTEX':
      return rule.memberIds.map(name).join('、') + ' 中最多一项'
    case 'COOCCURRENCE':
      return name(rule.dependentId) + ' 需要 ' + rule.requiredIds.map(name).join('、')
  }
}
async function loadRows() {
  rows.value = await api.constraints({ ...filters, page: page.value })
}
function search(reset = false) {
  if (reset) Object.assign(filters, { keyword: '', targetType: '', kind: '', status: '' })
  page.value = 1
  return run(loadRows)
}
onMounted(() =>
  run(async () => {
    await loadRows()
    if (session.has('role:view')) roles.value = await api.allRoles()
    if (session.has('application:view')) catalog.value = await loadCatalog()
  }),
)
function clearMembers() {
  form.singleId = undefined
  form.multipleIds = []
}
function open(rule?: Constraint) {
  formError.value = ''
  clearMembers()
  editingId.value = rule?.id
  form.name = rule?.name ?? ''
  form.targetType = rule?.targetType ?? (session.has('role:view') ? 'UR' : 'RP')
  form.kind = rule?.kind ?? 'CARDINALITY'
  form.maxCount = rule?.kind === 'CARDINALITY' ? rule.maxCount : 1
  if (rule?.kind === 'CARDINALITY') form.singleId = rule.memberId
  if (rule?.kind === 'MUTEX') form.multipleIds = [...rule.memberIds]
  if (rule?.kind === 'COOCCURRENCE') {
    form.singleId = rule.dependentId
    form.multipleIds = [...rule.requiredIds]
  }
  editing.value = true
}
function show(id: number, edit = false) {
  return run(async () => {
    const rule = await api.constraint(id)
    if (edit) open(rule)
    else detail.value = rule
  })
}
function input(): ConstraintInput {
  const { name, targetType, kind, singleId, multipleIds, maxCount } = form
  const base = { name: name.trim(), targetType }
  switch (kind) {
    case 'CARDINALITY':
      if (singleId === undefined) throw new Error('请选择受限' + memberLabel.value + '。')
      return { ...base, kind, memberId: singleId, maxCount }
    case 'MUTEX':
      if (multipleIds.length < 2) throw new Error('互斥组至少选择两项。')
      return { ...base, kind, memberIds: multipleIds }
    case 'COOCCURRENCE':
      if (singleId === undefined) throw new Error('请选择依赖项。')
      if (!multipleIds.length) throw new Error('请至少选择一项前置项。')
      return { ...base, kind, dependentId: singleId, requiredIds: multipleIds }
  }
}
async function save() {
  const result = await runForm(() => api.saveConstraint(editingId.value, input()), '约束已保存')
  if (result) {
    editing.value = false
    await run(loadRows)
  } else {
    await nextTick()
    editor.value?.scrollIntoView?.({ block: 'start' })
  }
}
async function change(rule: Constraint, remove = false) {
  const status = rule.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  const verb = remove ? '删除' : status === 'ACTIVE' ? '启用' : '停用'
  if (!(await confirmAction('确定' + verb + '「' + rule.name + '」？', verb + '约束'))) return
  await run(async () => {
    if (remove) {
      await api.deleteConstraint(rule.id)
      if (page.value > 1 && rows.value.items.length === 1) page.value--
    } else await api.setConstraintStatus(rule.id, status)
    await loadRows()
  })
}
</script>
<template>
  <div class="page-head">
    <div>
      <h1>约束管理</h1>
      <p>限制用户拥有的角色和角色拥有的权限。</p>
    </div>
    <ActionButton type="primary" permission="constraint:create" @click="open()">
      <el-icon><Plus /></el-icon>
      新增约束
    </ActionButton>
  </div>
  <ConstraintError :message="error" />
  <form class="panel filter-panel" @submit.prevent="search()">
    <div class="filter-fields">
      <label>
        约束名称
        <input v-model="filters.keyword" type="search" maxlength="128" placeholder="搜索约束名称" />
      </label>
      <label>
        适用关系
        <select v-model="filters.targetType">
          <option value="">全部关系</option>
          <option v-for="(name, key) in targets" :key="key" :value="key">{{ name }}</option>
        </select>
      </label>
      <label>
        约束类型
        <select v-model="filters.kind">
          <option value="">全部类型</option>
          <option v-for="(name, key) in kinds" :key="key" :value="key">{{ name }}</option>
        </select>
      </label>
      <label>
        状态
        <select v-model="filters.status">
          <option value="">全部状态</option>
          <option value="ACTIVE">已启用</option>
          <option value="DISABLED">已停用</option>
        </select>
      </label>
    </div>
    <div class="filter-actions">
      <el-button @click="search(true)">重置</el-button>
      <el-button type="primary" native-type="submit">
        <el-icon><Search /></el-icon>
        搜索
      </el-button>
    </div>
  </form>
  <section class="panel" v-loading="busy">
    <div class="panel-heading"><h2>约束列表</h2></div>
    <el-table :data="rows.items" empty-text="暂无符合条件的约束。">
      <el-table-column label="约束名称" min-width="160" prop="name" />
      <el-table-column label="适用关系" min-width="125">
        <template #default="{ row }">{{ targets[row.targetType as TargetType] }}</template>
      </el-table-column>
      <el-table-column label="类型" width="80">
        <template #default="{ row }">
          <span class="status-pill">{{ kinds[row.kind as Constraint['kind']] }}</span>
        </template>
      </el-table-column>
      <el-table-column label="约束内容" min-width="220">
        <template #default="{ row }">
          {{ describe(row) }}
          <span v-if="row.kind === 'CARDINALITY'" class="cell-subtitle">
            已占用 {{ row.usage.count }} / {{ row.maxCount }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="95">
        <template #default="{ row }">
          <span class="status-pill" :class="row.status === 'ACTIVE' ? 'positive' : 'inactive'">
            {{ row.status === 'ACTIVE' ? '已启用' : '已停用' }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="225" align="right">
        <template #default="{ row }">
          <el-button type="primary" text @click="show(row.id)">详情</el-button>
          <ActionButton
            permission="constraint:edit"
            type="primary"
            text
            @click="show(row.id, true)"
          >
            编辑
          </ActionButton>
          <ActionButton permission="constraint:status" text type="primary" @click="change(row)">
            {{ row.status === 'ACTIVE' ? '停用' : '启用' }}
          </ActionButton>
          <ActionButton
            permission="constraint:delete"
            text
            type="danger"
            :disabled="row.status === 'ACTIVE'"
            :title="row.status === 'ACTIVE' ? '请先停用约束' : ''"
            @click="change(row, true)"
          >
            删除
          </ActionButton>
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
        @current-change="run(loadRows)"
      />
    </div>
  </section>
  <el-dialog :model-value="!!detail" title="约束详情" width="560px" @close="detail = undefined">
    <template v-if="detail">
      <h3>{{ detail.name }}</h3>
      <p class="muted">{{ targets[detail.targetType] }} · {{ kinds[detail.kind] }}</p>
      <p>{{ describe(detail) }}</p>
      <section v-if="detail.kind === 'CARDINALITY'" class="detail-section">
        <h3>已占用 {{ detail.usage.count }} / {{ detail.maxCount }}</h3>
        <p v-for="holder in detail.usage.holders" :key="holder.id">
          {{ holder.name }}
          <small>#{{ holder.id }}</small>
        </p>
        <p class="muted" v-if="detail.usage.count > detail.usage.holders.length">
          管理范围外的用户仅计入总数。
        </p>
      </section>
    </template>
  </el-dialog>
  <el-dialog
    v-model="editing"
    :title="editingId ? '编辑约束' : '新增约束'"
    width="960px"
    destroy-on-close
    :close-on-click-modal="false"
    :show-close="!saving"
    :close-on-press-escape="!saving"
  >
    <form ref="editor" id="constraint-form" @submit.prevent="save">
      <ConstraintError :message="formError" />
      <fieldset :disabled="saving" class="plain-fieldset">
        <div class="rule-fields" :class="{ 'has-limit': form.kind === 'CARDINALITY' }">
          <label for="rule-name">
            约束名称
            <input id="rule-name" v-model="form.name" maxlength="24" pattern=".*\S.*" required />
          </label>
          <label for="rule-target">
            适用关系
            <select id="rule-target" v-model="form.targetType" @change="clearMembers">
              <option v-for="(name, key) in targets" :key="key" :value="key">{{ name }}</option>
            </select>
          </label>
          <label for="rule-kind">
            约束类型
            <select id="rule-kind" v-model="form.kind" @change="clearMembers">
              <option v-for="(name, key) in kinds" :key="key" :value="key">{{ name }}</option>
            </select>
          </label>
          <label v-if="form.kind === 'CARDINALITY'" for="max-count">
            {{
              form.targetType === 'UR' ? '有效拥有该角色的用户数上限' : '直接拥有该权限的角色数上限'
            }}
            <input
              id="max-count"
              v-model.number="form.maxCount"
              type="number"
              min="0"
              max="2147483647"
              required
            />
          </label>
        </div>
        <p v-if="!members[form.targetType].size" class="muted detail-section">
          暂无可选{{ memberLabel }}，请检查{{
            form.targetType === 'UR' ? '角色' : '应用'
          }}列表和查看权限。
        </p>
        <ConstraintMembers
          v-else
          :key="form.targetType + form.kind"
          v-model:single-id="form.singleId"
          v-model:multiple-ids="form.multipleIds"
          :kind="form.kind"
          :target-type="form.targetType"
          :roles="roles"
          :catalog="catalog"
          :labels="members[form.targetType]"
        />
      </fieldset>
    </form>
    <template #footer>
      <div class="dialog-actions">
        <el-button :disabled="saving" @click="editing = false">取消</el-button>
        <el-button
          type="primary"
          native-type="submit"
          form="constraint-form"
          :loading="saving"
          :disabled="!members[form.targetType].size"
        >
          保存约束
        </el-button>
      </div>
    </template>
  </el-dialog>
</template>

<style scoped>
.rule-fields {
  display: grid;
  grid-template-columns: 2fr 1fr 1fr;
  gap: 12px 16px;
  color: #263f53;
  font-size: 13px;
  align-items: end;
}
.rule-fields.has-limit {
  grid-template-columns: minmax(0, 2fr) 1fr 1fr minmax(180px, 1.3fr);
}
@media (max-width: 760px) {
  .rule-fields,
  .rule-fields.has-limit {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .rule-fields label:first-child,
  .rule-fields label[for='max-count'] {
    grid-column: 1 / -1;
  }
}
</style>
