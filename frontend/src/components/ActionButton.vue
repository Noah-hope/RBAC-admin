<script setup lang="ts">
import { useSession } from '../stores/session'
defineProps<{
  permission?: string
  type?: 'primary' | 'danger' | 'success' | 'warning' | 'info'
  text?: boolean
  disabled?: boolean
  loading?: boolean
}>()
const emit = defineEmits<{ click: [] }>()
const session = useSession()
</script>
<template>
  <el-button
    v-if="session.has(permission)"
    :type="type"
    :text="text"
    :disabled="disabled"
    :loading="loading"
    @click="emit('click')"
  >
    <slot />
  </el-button>
</template>
