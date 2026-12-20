<script setup lang="ts">
import { computed, ref, onMounted } from 'vue'
import { Search } from '@element-plus/icons-vue'
import { api } from '../api'
import type { UserAuthorization, AccessPreview, Application } from '../api/types'
import { useSession } from '../stores/session'
import { useTask } from '../composables/useTask'
import TaskError from '../components/TaskError.vue'
import AuthorizationPermissions from '../components/AuthorizationPermissions.vue'
import AuthorizationRoles from '../components/AuthorizationRoles.vue'

const session = useSession()
const { busy, error, run } = useTask()
const { busy: checking, error: previewError, run: runCheck } = useTask()
const mine = ref<UserAuthorization>()
const applications = ref<Application[]>([])
const applicationCode = ref('')
const operationId = ref('')
const preview = ref<AccessPreview & { applicationCode: string; operationId: string }>()
const roleNames = computed(() => new Map(mine.value?.roles.map((r) => [r.roleId, r.roleName])))
const appId = ref<number>()
const appNames = computed(
  () => new Map(mine.value?.permissions.map((p) => [p.applicationId, p.applicationName])),
)
const visible = computed(
  () =>
    mine.value?.permissions.filter((p) => !appId.value || appId.value === p.applicationId) ?? [],
)
async function load() {
  await run(async () => {
    mine.value = await api.mine()
    if (appId.value && !appNames.value.has(appId.value)) appId.value = undefined
  })
  applications.value = []
  if (session.has('application:view'))
    await runCheck(async () => {
      applications.value = await api.allApplications()
    })
}
async function refresh() {
  await run(() => session.refresh())
  if (!error.value && session.has('permission:viewOwn')) await load()
}
onMounted(load)
async function check() {
  const code = applicationCode.value.trim(),
    operation = operationId.value.trim()
  preview.value = undefined
  await runCheck(async () => {
    const result = await api.applicationAccess(code, operation)
    preview.value = { ...result, applicationCode: code, operationId: operation }
  })
}
</script>
<template>
  <div class="page-head">
    <div>
      <h1>我的权限</h1>
      <p>{{ session.user?.name }} · {{ session.user?.no }}</p>
    </div>
    <el-button @click="refresh" :loading="busy">刷新权限</el-button>
  </div>
  <TaskError :message="error" />
  <div class="my-layout">
    <div>
      <section class="panel">
        <div class="panel-heading"><h2>应用访问预览</h2></div>
        <form class="form-stack panel-body" @submit.prevent="check">
          <label for="app-code">应用编码</label>
          <input
            id="app-code"
            v-model="applicationCode"
            required
            :disabled="checking"
            list="applications"
            maxlength="64"
            pattern="[a-z][a-z0-9\-]*"
            placeholder="例如 permission-center"
            @input="preview = undefined"
          />
          <datalist id="applications">
            <option v-for="app in applications" :key="app.id" :value="app.code">
              {{ app.name }}
            </option>
          </datalist>
          <label for="operation">接口标识（选填）</label>
          <input
            id="operation"
            v-model="operationId"
            :disabled="checking"
            maxlength="128"
            pattern="(?![.]{1,2}$)[A-Za-z0-9._:\-]+"
            placeholder="留空查看所有可调用接口"
            @input="preview = undefined"
          />
          <el-button type="primary" native-type="submit" :loading="checking">
            <el-icon><Search /></el-icon>
            预览访问资格
          </el-button>
          <TaskError :message="previewError" />
          <div v-if="preview" class="access-result" aria-live="polite">
            <strong>{{ preview.applicationCode }}</strong>
            <span class="status-pill" :class="preview.loginAllowed ? 'positive' : 'inactive'">
              {{ preview.loginAllowed ? '允许登录' : '不可登录' }}
            </span>
            <p v-if="preview.operationId">
              {{ preview.operationId }} ·
              {{ preview.operationIds.includes(preview.operationId) ? '允许调用' : '不可调用' }}
            </p>
            <template v-else>
              <p>可调用接口（{{ preview.operationIds.length }}）</p>
              <code v-for="operation in preview.operationIds" :key="operation">
                {{ operation }}
              </code>
            </template>
          </div>
        </form>
      </section>
      <section class="panel" v-if="mine">
        <div class="panel-heading"><h2>我的角色</h2></div>
        <div class="panel-body"><AuthorizationRoles :roles="mine.roles" /></div>
      </section>
    </div>
    <section class="panel" v-loading="busy">
      <div class="panel-heading">
        <h2>
          有效权限
          <span class="count">{{ visible.length }}</span>
        </h2>
        <select v-model="appId" aria-label="按应用查看权限">
          <option :value="undefined">全部应用</option>
          <option v-for="[id, name] in appNames" :key="id" :value="id">{{ name }}</option>
        </select>
      </div>
      <div v-if="mine" class="panel-body">
        <AuthorizationPermissions :permissions="visible" :role-names="roleNames" />
      </div>
    </section>
  </div>
</template>
