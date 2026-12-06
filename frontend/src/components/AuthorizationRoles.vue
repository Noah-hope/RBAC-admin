<script setup lang="ts">
import type { AuthorizationRole } from '../api/types'

defineProps<{ roles: AuthorizationRole[] }>()
</script>

<template>
  <div v-for="role in roles" :key="role.id" class="authorization-line authorization-role">
    <strong>{{ role.name }}</strong>
    <div class="tag-list">
      <span v-if="role.directAssigned" class="status-pill positive">直接分配</span>
      <span v-if="role.inherited" class="status-pill inherited">
        {{ role.inheritanceEffective ? '继承' : '继承未生效' }}
      </span>
      <span v-if="!role.effective" class="status-pill inactive">未生效</span>
    </div>
  </div>
  <p v-if="!roles.length" class="muted">暂无角色</p>
</template>
