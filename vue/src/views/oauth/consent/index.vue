<template>
  <AuthPage title="确认应用授权" :intro="intro">
    <form v-if="context" ref="form" method="post" :action="authorizePath" @submit.prevent>
      <input type="hidden" name="client_id" :value="context.clientId" />
      <input type="hidden" name="state" :value="context.state" />
      <input type="hidden" name="_csrf" :value="context.csrfToken" />
      <ul>
        <li v-for="scope in context.scopes" :key="scope">
          <label><input v-model="selected" type="checkbox" name="scope" :value="scope" />{{ scope }}</label>
        </li>
      </ul>
      <p>仅在你信任该应用时允许访问。</p>
      <div class="actions">
        <el-button size="large" :disabled="submitting" @click="submit(false)">拒绝</el-button>
        <el-button size="large" type="primary" :disabled="submitting || !selected.length" @click="submit(true)">允许所选权限</el-button>
      </div>
    </form>
    <el-button v-else-if="errorMessage" size="large" class="submit-button" @click="router.replace('/index')">返回工作台</el-button>
  </AuthPage>
</template>

<script setup>
import { computed, nextTick, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { authorizePath } from '@/core/oauth'
import AuthPage from '@/views/login/AuthPage.vue'
import { consentContext } from './api'

const route = useRoute()
const router = useRouter()
const context = ref(null)
const form = ref()
const submitting = ref(false)
const selected = ref([])
const errorMessage = ref('')
const intro = computed(() => errorMessage.value ||
  (context.value ? '应用 ' + context.value.clientId + ' 请求获得以下权限' : '正在读取授权请求，请稍候。'))

onMounted(async () => {
  try {
    const flow = route.query.flow
    if (window.parent !== window || typeof flow !== 'string' || !flow) throw new Error('请从应用重新发起授权')
    const data = await consentContext(flow)
    if (!data?.state || !data.clientId || !data.csrfToken || !Array.isArray(data.scopes) || !data.scopes.length) {
      throw new Error('授权请求已失效，请从应用重新发起授权')
    }
    context.value = data
    selected.value = [...data.scopes]
  } catch (error) {
    errorMessage.value = error.message || '授权请求已失效，请从应用重新发起授权'
  }
})

// 浏览器跟随认证服务 302 回到请求应用。拒绝时清空所有 scope，使用服务端签发的表单 state。
async function submit(allow) {
  if (submitting.value) return
  submitting.value = true
  if (!allow) selected.value = []
  await nextTick()
  form.value.submit()
}
</script>

<style scoped>
ul { padding: 0; margin: 0; list-style: none; border-block: 1px solid #eee; }
label { display: flex; align-items: center; gap: 10px; padding: 14px 0; cursor: pointer; overflow-wrap: anywhere; }
input { width: 16px; height: 16px; margin: 0; accent-color: #202020; }
p { margin: 16px 0 28px; font-size: 13px; color: #666; }
.actions { display: flex; gap: 12px; }
.actions :deep(.el-button) { flex: 1; margin: 0; height: 48px; border-radius: 3px; }
</style>
