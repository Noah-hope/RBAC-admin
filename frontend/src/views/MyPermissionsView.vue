<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { api } from '../api'
import type { ApiOption, MyPermissions } from '../api/types'
import { useSession } from '../stores/session'
import { useTask } from '../composables/useTask'
import AuthorizationPermissions from '../components/AuthorizationPermissions.vue'
import TaskError from '../components/TaskError.vue'

const session = useSession()
const { busy, error, run } = useTask()
const { busy: checking, error: checkError, run: runCheck } = useTask()
const data = ref<MyPermissions>({ businessRoles: [], applications: [] })
const appCode = ref('')
const operation = ref('')
const operations = ref<ApiOption[]>([])
const result = ref('')
const roles = computed(
  () =>
    data.value.authorization?.roles.filter((role) => role.effective) ?? data.value.businessRoles,
)
const management = computed(() =>
  session.totalAdmin ? '总管理员' : session.administrator ? '部门管理员' : '',
)

async function selectApplication() {
  const selected = appCode.value
  operations.value = []
  operation.value = ''
  result.value = ''
  checkError.value = ''
  if (!selected) return
  await runCheck(async () => {
    const options = await api.allApplicationApiOptions(selected)
    if (appCode.value === selected) {
      operations.value = options
      operation.value = options[0]?.operationId ?? ''
    }
  })
}

async function checkAccess(mode: 'login' | 'api') {
  result.value = ''
  const selected = appCode.value
  await runCheck(async () => {
    const access = await api.applicationAccess(
      selected,
      mode === 'api' ? operation.value : undefined,
    )
    if (appCode.value !== selected) return
    result.value =
      mode === 'login'
        ? access.loginAllowed
          ? '可以登录该应用。'
          : '没有该应用的登录权限。'
        : access.apiAllowed
          ? '可以调用该接口。'
          : '没有该接口的调用权限。'
  })
}

onMounted(async () => {
  await run(async () => {
    data.value = await api.mine()
    appCode.value = data.value.applications[0]?.applicationCode ?? ''
  })
  await selectApplication()
})
</script>

<template>
  <div class="page-head"><h1>我的权限</h1></div>
  <TaskError :message="error" />
  <section class="panel profile">
    <span class="avatar square" aria-hidden="true">{{ session.user?.name.slice(0, 1) }}</span>
    <div>
      <h2>{{ session.user?.name }}</h2>
      <p class="muted">{{ session.user?.no }}</p>
    </div>
    <div class="tag-list">
      <span
        v-if="management && !roles.some((role) => role.name === management)"
        class="status-pill positive"
      >
        {{ management }}
      </span>
      <span v-for="role in roles" :key="role.id" class="status-pill positive">{{ role.name }}</span>
    </div>
  </section>
  <section class="panel my-authorization" aria-label="关联权限" v-loading="busy">
    <AuthorizationPermissions :applications="data.authorization?.applications ?? []" />
  </section>
  <details class="panel access-panel" v-if="data.applications.length">
    <summary>检查应用登录与接口权限</summary>
    <div class="access-controls">
      <label>
        应用
        <select v-model="appCode" @change="selectApplication">
          <option
            v-for="app in data.applications"
            :key="app.applicationId"
            :value="app.applicationCode"
          >
            {{ app.applicationName }}
          </option>
        </select>
      </label>
      <el-button :disabled="checking || !appCode" @click="checkAccess('login')">
        检查登录权
      </el-button>
      <label>
        接口
        <select v-model="operation" :disabled="!operations.length">
          <option v-if="!operations.length" value="">暂无接口</option>
          <option v-for="item in operations" :key="item.operationId" :value="item.operationId">
            {{ item.httpMethod }} {{ item.operationId }}
          </option>
        </select>
      </label>
      <el-button :disabled="checking || !operation" @click="checkAccess('api')">
        检查接口权限
      </el-button>
    </div>
    <TaskError :message="checkError" />
    <p v-if="result" class="muted access-result" role="status">{{ result }}</p>
  </details>
</template>
