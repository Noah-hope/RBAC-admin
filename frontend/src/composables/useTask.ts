import { ref, shallowRef } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

export function useTask() {
  const busy = ref(false)
  const error = shallowRef<Error | string>('')
  async function run<T>(action: () => Promise<T>, success?: string): Promise<T | undefined> {
    busy.value = true
    error.value = ''
    try {
      const result = await action()
      if (success) ElMessage.success(success)
      return result
    } catch (failure) {
      error.value = failure as Error
    } finally {
      busy.value = false
    }
  }
  return { busy, error, run }
}
export async function confirmAction(message: string, title: string, confirmLabel = '确认') {
  try {
    await ElMessageBox.confirm(message, title, {
      confirmButtonText: confirmLabel,
      cancelButtonText: '取消',
      customClass: 'prototype-confirm',
    })
    return true
  } catch {
    return false
  }
}
