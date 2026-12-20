<script setup lang="ts">
import { computed } from 'vue'
import { ElMessage } from 'element-plus'
import { useSession } from '../stores/session'
const props = defineProps<{
  permission: string | readonly string[]
  type?: 'primary' | 'danger' | 'success' | 'warning' | 'info'
  text?: boolean
  disabled?: boolean
  loading?: boolean
}>()
const emit = defineEmits<{ click: [] }>()
const session = useSession()
const allowed = computed(() =>
  typeof props.permission === 'string'
    ? session.has(props.permission)
    : props.permission.every(session.has),
)
function handleClick() {
  if (!allowed.value) {
    ElMessage.warning({
      message: '当前账号没有此操作权限',
      placement: 'bottom-right',
      duration: 3500,
      grouping: true,
    })
    return
  }
  emit('click')
}
</script>
<template>
  <el-button
    :class="{ 'action-locked': !allowed }"
    :title="allowed ? undefined : '无操作权限'"
    :type="allowed ? type : undefined"
    :text="allowed && text"
    :disabled="allowed && disabled"
    :loading="loading"
    @click="handleClick"
  >
    <slot />
  </el-button>
</template>
