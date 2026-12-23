<script setup lang="ts">
import { ApiError } from '../api/http'
import type { ConstraintConflicts } from '../api/types'
import TaskError from './TaskError.vue'

defineProps<{ message: string | Error }>()
function summarize({ targetType, count, holders }: ConstraintConflicts) {
  if (targetType === 'RP') return `涉及 ${count} 个角色`
  const hidden = count - holders.length
  return `涉及 ${count} 名用户` + (hidden ? `，其中 ${hidden} 名用户在管理范围外` : '')
}
</script>

<template>
  <section
    v-if="message instanceof ApiError && message.violations?.length"
    role="alert"
    class="task-error constraint-error"
  >
    <strong>{{ message.detail }}</strong>
    <div v-for="{ ruleId, ruleName, reason, conflicts } in message.violations" :key="ruleId">
      <strong>「{{ ruleName }}」</strong>
      {{ reason }}
      <template v-if="conflicts">
        <div>{{ summarize(conflicts) }}</div>
        <ul
          v-if="conflicts.holders.length"
          :aria-label="ruleName + '涉及的' + (conflicts.targetType === 'UR' ? '用户' : '角色')"
          tabindex="0"
        >
          <li v-for="holder in conflicts.holders" :key="holder.id">
            {{ holder.name }} #{{ holder.id }}
          </li>
        </ul>
      </template>
    </div>
  </section>
  <TaskError v-else :message="message" />
</template>

<style scoped>
.constraint-error {
  padding: 10px 16px;
  border-radius: var(--el-border-radius-base);
  background: var(--el-color-error-light-9);
  color: #812828;
  line-height: 1.7;
  overflow-wrap: anywhere;
}
.constraint-error > div {
  margin-top: 6px;
}
.constraint-error ul {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 16px;
  margin: 4px 0 0;
  padding: 0;
  list-style: none;
  max-height: 7rem;
  overflow-y: auto;
}
</style>
