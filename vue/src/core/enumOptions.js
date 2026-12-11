import { onMounted, ref } from 'vue'
import { useRequestController } from './requestController'

export function useEnumOptions(fetchOptions, canLoad) {
  const options = ref([])
  const error = ref('')
  const nextRequest = useRequestController()

  async function load() {
    if (!canLoad()) return
    const request = nextRequest()
    try {
      const items = await fetchOptions(request)
      if (!Array.isArray(items) || !items.length) throw new Error('未取得可用选项')
      if (!request.signal.aborted) {
        options.value = items
        error.value = ''
      }
    } catch (cause) {
      if (!request.signal.aborted) error.value = cause.message || '加载失败'
    }
  }

  onMounted(load)
  return { options, error, load }
}
