<template>
  <AuthPage v-if="!framed" :title="errorMessage ? '登录未完成' : '正在进入工作台'" :intro="errorMessage || '正在确认授权，请稍候。'">
    <el-button v-if="errorMessage" type="primary" size="large" class="submit-button" @click="router.replace(loginLocation(target))">重新登录</el-button>
  </AuthPage>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { consumeCallback, loginReturnPath, replyToParent } from '@/core/oauth'
import { clearMenuRoutes, loginLocation } from '@/core/router'
import { useSession } from '@/core/session'
import AuthPage from '@/views/login/AuthPage.vue'
import { exchangeCode } from './api'

const framed = window.parent !== window
const session = useSession()
const route = useRoute()
const router = useRouter()
const errorMessage = ref('')
let target = ''

onMounted(async () => {
  // 不将授权码留在地址栏、浏览历史和后续页面的 Referer 中。
  const { fullPath, query: result } = route
  history.replaceState({ ...history.state, current: route.path }, '', route.path)
  if (framed) return replyToParent(result)
  try {
    const { request, code } = consumeCallback(result)
    target = loginReturnPath(request.target)
    const data = await exchangeCode(request, code)
    if (route.fullPath !== fullPath) return
    session.signIn(data)
    clearMenuRoutes()
    await router.replace(target || '/index')
  } catch (error) {
    errorMessage.value = error.response ? '授权码验证失败，请重新登录' : error.message
  }
})
</script>
