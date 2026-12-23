<script setup lang="ts">
defineProps<{ message: string | Error }>()
</script>
<template>
  <el-alert
    v-if="message"
    :title="typeof message === 'string' ? message : message.message"
    type="error"
    show-icon
    :closable="false"
    class="task-error"
    role="alert"
  />
</template>
<style scoped>
.task-error :deep(.el-alert__title) {
  white-space: pre-line;
  overflow-wrap: anywhere;
}
</style>
