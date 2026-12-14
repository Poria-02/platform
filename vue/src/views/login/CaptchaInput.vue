<template>
  <div class="captcha-row">
    <el-input v-model="code" name="verifyCode" size="large" autocomplete="one-time-code" :disabled="disabled || !randomStr" placeholder="请输入验证码" />
    <button class="captcha-button" type="button" :disabled="loading || disabled" title="刷新验证码" aria-label="刷新验证码" @click="refresh">
      <img v-if="imageUrl" :src="imageUrl" alt="验证码" />
      <span v-else>{{ loading ? '加载中' : '点击刷新' }}</span>
    </button>
  </div>
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus/es/components/message/index.mjs'
import { captcha } from './api'

// 登录和过期改密各自持有一张验证码。图片获取成功后才向所属表单提供本次随机值。
defineProps({ disabled: Boolean })
const code = defineModel({ type: String, required: true })
const randomStr = defineModel('randomStr', { type: String, required: true })
const imageUrl = ref('')
const loading = ref(false)
let request

function clearImage() {
  request?.abort()
  if (imageUrl.value) URL.revokeObjectURL(imageUrl.value)
  imageUrl.value = ''
}

async function refresh() {
  clearImage()
  code.value = ''
  randomStr.value = ''
  loading.value = true
  const controller = new AbortController()
  request = controller
  try {
    const key = crypto.randomUUID?.() || Array.from(crypto.getRandomValues(new Uint8Array(16)), byte => byte.toString(16).padStart(2, '0')).join('')
    const blob = await captcha(key, { signal: controller.signal })
    if (controller.signal.aborted) return
    imageUrl.value = URL.createObjectURL(blob)
    randomStr.value = key
  } catch {
    if (!controller.signal.aborted) ElMessage.error('验证码加载失败，请点击图片重试')
  } finally {
    if (request === controller) loading.value = false
  }
}

defineExpose({ refresh })
onMounted(refresh)
onBeforeUnmount(clearImage)
</script>

<style scoped>
.captcha-row { display: flex; width: 100%; gap: 12px; }
.captcha-row :deep(.el-input) { flex: 1; min-width: 0; }
.captcha-button { width: 126px; height: var(--captcha-height, 48px); flex: 0 0 126px; overflow: hidden; padding: 0; border: 1px solid #e1e1e1; border-radius: 3px; background: #fff; color: #858585; cursor: pointer; }
.captcha-button:hover { border-color: #a0a0a0; }
.captcha-button:focus-visible { outline: 2px solid #303030; outline-offset: 3px; }
.captcha-button:disabled { cursor: wait; }
.captcha-button img { display: block; width: 100%; height: 100%; object-fit: contain; }
@media (max-width: 600px) {
  .captcha-row { gap: 8px; }
  .captcha-button { width: 110px; flex-basis: 110px; }
}
</style>
