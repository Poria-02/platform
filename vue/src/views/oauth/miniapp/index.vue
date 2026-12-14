<template>
  <AuthPage title="资料授权测试" :intro="intro">
    <dl v-if="profile">
      <dt>用户编号</dt><dd>{{ profile.id }}</dd>
      <dt>用户名</dt><dd>{{ profile.username || '未返回' }}</dd>
    </dl>
    <el-button type="primary" size="large" class="submit-button" :loading="busy" @click="proceed">
      {{ profile ? '退出测试会话' : '登录并授权' }}
    </el-button>
    <p>当前使用浏览器模拟 miniapp。建议在独立隐私窗口验证，避免切换工作台账号。</p>
  </AuthPage>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import AuthPage from '@/views/login/AuthPage.vue'
import { readProfile, startAuthorization } from './api'

const route = useRoute()
const profile = ref(null)
const busy = ref(false)
const error = ref('')
const intro = computed(() => error.value || (profile.value
  ? '已通过 OIDC 获取基础资料，未申请管理台访问权限。'
  : '使用平台账号验证授权码和 PKCE，仅申请 openid 与 profile。'))

onMounted(async () => {
  if (window.parent !== window) {
    error.value = '请在独立窗口打开此页'
    return
  }
  const result = route.query
  if (!result.code && !result.error) return
  history.replaceState({ ...history.state, current: route.path }, '', route.path)
  busy.value = true
  try {
    profile.value = await readProfile(result)
  } catch (cause) {
    error.value = cause.response ? '资料授权失败，请重试' : cause.message
  } finally {
    busy.value = false
  }
})

async function proceed() {
  if (busy.value || window.parent !== window) return
  error.value = ''
  busy.value = true
  try {
    if (!profile.value) {
      location.replace(await startAuthorization())
      return
    }
    await profile.value.signOut()
    profile.value = null
  } catch (cause) {
    error.value = cause.response ? '认证服务请求失败，请重试' : cause.message
  } finally {
    busy.value = false
  }
}
</script>

<style scoped>
dl { display: grid; grid-template-columns: auto 1fr; gap: 14px 24px; margin-bottom: 28px; font-size: 15px; }
dt, p { color: #777; }
dd { margin: 0; overflow-wrap: anywhere; }
p { margin-top: 20px; font-size: 13px; line-height: 1.7; }
</style>
