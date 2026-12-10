import { defineStore } from 'pinia'
import { ref } from 'vue'

export const useUi = defineStore('ui', () => {
  const requestOpen = ref(false)
  const requestedCode = ref('')
  const requestedApplication = ref<number>()
  const requestRevision = ref(0)
  function askAccess(code = '', applicationId?: number) {
    requestedCode.value = code
    requestedApplication.value = applicationId
    requestOpen.value = true
  }
  return { requestOpen, requestedCode, requestedApplication, requestRevision, askAccess }
})
