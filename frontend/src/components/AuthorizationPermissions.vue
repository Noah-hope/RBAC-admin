<script setup lang="ts">
import type { AuthorizationApplication } from '../api/types'

defineProps<{
  applications: AuthorizationApplication[]
  role?: boolean
}>()

const names = (roles: { name: string }[]) => roles.map((entry) => entry.name).join('、')
</script>

<template>
  <p v-if="!applications.some((app) => app.permissions.length)" class="empty-note">
    暂无关联权限。
  </p>
  <section
    v-for="app in applications.filter((entry) => entry.permissions.length)"
    :key="app.applicationId"
    class="authorization-app"
  >
    <h4>
      <span class="authorization-app-tag">{{ app.applicationName }}</span>
    </h4>
    <div
      v-for="permission in app.permissions"
      :key="permission.id"
      class="authorization-permission"
    >
      <div class="authorization-line">
        <div>
          <strong>{{ permission.name }}</strong>
          <code class="permission-code">{{ permission.code }}</code>
        </div>
        <div class="tag-list">
          <span v-if="permission.directSourceRoles.length" class="status-pill positive">
            {{ role ? '直接配置' : '直接来自' + names(permission.directSourceRoles) }}
          </span>
          <span v-if="permission.inheritedSourceRoles.length" class="status-pill inherited">
            继承自{{ names(permission.inheritedSourceRoles) }}
          </span>
          <span v-if="permission.accountDefault" class="status-pill">账号默认</span>
          <span v-if="!permission.effective" class="status-pill inactive">未生效</span>
        </div>
      </div>
      <div
        v-for="endpoint in permission.apis"
        :key="endpoint.apiId ?? endpoint.kind"
        class="authorization-endpoint"
      >
        <span class="status-pill http-method">{{ endpoint.httpMethod }}</span>
        <code class="permission-code">{{ endpoint.path }}</code>
      </div>
    </div>
  </section>
</template>
