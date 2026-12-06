<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { Search } from '@element-plus/icons-vue'
import { useSession } from '../stores/session'
import { api } from '../api'
import type { OperationLog, Page } from '../api/types'
import { formatTime, useTask } from '../composables/useTask'
import TaskError from '../components/TaskError.vue'
const { busy, error, run } = useTask(),
  page = ref(1),
  keyword = ref('')
const rows = ref<Page<OperationLog>>({ items: [], page: 1, pageSize: 20, total: 0 })
async function load() {
  await run(async () => {
    rows.value = await api.logs({ page: page.value, keyword: keyword.value })
  })
}
const session = useSession()
const scope = ref('本部门及下级部门')
let searchTimer: ReturnType<typeof setTimeout>
function search() {
  page.value = 1
  void load()
}
function scheduleSearch() {
  clearTimeout(searchTimer)
  searchTimer = setTimeout(search, 240)
}
onUnmounted(() => clearTimeout(searchTimer))
onMounted(async () => {
  await load()
  if (!session.totalAdmin)
    await run(async () => {
      const name = (await api.departments()).departments[0]?.name
      if (name) scope.value = name + '及下级部门'
    })
})
</script>
<template>
  <div class="page-head">
    <div>
      <h1>操作记录</h1>
      <p>查看管理操作的时间、对象和结果。</p>
    </div>
  </div>
  <TaskError :message="error" />
  <div class="scope">
    <strong>查看范围</strong>
    {{ session.totalAdmin ? '全部部门' : scope }}
  </div>
  <section class="panel" v-loading="busy">
    <div class="panel-heading">
      <h2>记录列表</h2>
      <label class="prototype-search">
        <el-icon><Search /></el-icon>
        <input
          v-model="keyword"
          type="search"
          maxlength="100"
          placeholder="搜索操作人、对象或内容"
          aria-label="搜索操作记录"
          @input="scheduleSearch"
          @keydown.enter.prevent="search"
        />
      </label>
    </div>
    <el-table :data="rows.items" empty-text="暂无匹配的操作记录。">
      <el-table-column label="时间" min-width="170">
        <template #default="{ row }">{{ formatTime(row.occurredAt) }}</template>
      </el-table-column>
      <el-table-column prop="actorName" label="操作人" min-width="110" />
      <el-table-column prop="action" label="操作" min-width="130" />
      <el-table-column label="操作对象" min-width="150">
        <template #default="{ row }">
          <span>{{ row.targetNames.join('、') }}</span>
          <span v-if="row.detail" class="cell-subtitle">{{ row.detail }}</span>
        </template>
      </el-table-column>
      <el-table-column label="结果" min-width="100">
        <template #default="{ row }">
          <el-tag :type="row.result === 'SUCCESS' ? 'success' : 'danger'" effect="plain">
            {{ row.result === 'SUCCESS' ? '成功' : '失败' }}
          </el-tag>
        </template>
      </el-table-column>
    </el-table>
    <div class="pagination">
      <span class="muted">共 {{ rows.total }} 条记录</span>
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
</template>
