<template>
  <AuthPage :title="title" :intro="intro">
    <el-button v-if="session.pendingLogout" type="primary" size="large" class="submit-button" :loading="session.signingOut" @click="session.retryLogout()">
      {{ session.signingOut ? '正在退出' : '重试退出' }}
    </el-button>
    <el-button v-else-if="errorMessage || signedOut" type="primary" size="large" class="submit-button" @click="startLogin">重新登录</el-button>
    <el-form v-else-if="context" ref="formRef" :model="form" :rules="rules" :disabled="submitting" scroll-to-error :scroll-into-view-options="{ block: 'center', inline: 'nearest' }" label-position="top" @submit.prevent="submit">
      <el-form-item label="用户名" prop="username">
        <el-input v-model="form.username" name="username" size="large" autocomplete="username" placeholder="请输入用户名" />
      </el-form-item>
      <el-form-item label="密码" prop="password">
        <el-input v-model="form.password" name="password" size="large" type="password" show-password autocomplete="current-password" placeholder="请输入密码" />
      </el-form-item>
      <el-form-item label="验证码" prop="verifyCode" class="captcha-item">
        <CaptchaInput ref="captchaInput" v-model="form.verifyCode" v-model:random-str="form.randomStr" :disabled="submitting" />
      </el-form-item>
      <p class="login-help">看不清？点击验证码刷新</p>
      <el-button type="primary" size="large" class="submit-button" v-stable-loading="submitting" :loading="submitting" :disabled="!form.randomStr" native-type="submit">{{ isConsole ? '进入工作台' : '继续登录' }}</el-button>
    </el-form>
    <ExpiredPasswordDialog v-if="!session.pendingLogout" ref="passwordDialog" @closed="resumeLogin" />
  </AuthPage>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus/es/components/message/index.mjs'
import { useSession } from '@/core/session'
import { authorizePath, clearAuthorization, clientId, createAuthorization, loginReturnPath, resumeAuthorization } from '@/core/oauth'
import { credentialErrorMessage, login, loginContext } from './api'
import CaptchaInput from './CaptchaInput.vue'
import AuthPage from './AuthPage.vue'
import ExpiredPasswordDialog from './ExpiredPasswordDialog.vue'

const route = useRoute()
const router = useRouter()
const session = useSession()
const context = ref(null)
const errorMessage = ref('')
const signedOut = ref(Boolean(session.pendingLogout) || (route.query.signedOut === '1' && !route.query.flow))
const isConsole = computed(() => context.value?.clientId === clientId)
const title = computed(() => {
  if (session.signingOut) return '正在退出工作台'
  if (session.pendingLogout) return '仅本地退出'
  if (errorMessage.value) return '无法继续登录'
  if (signedOut.value) return '已退出工作台'
  if (!context.value) return '正在验证登录状态'
  return isConsole.value ? '登录工作台' : '登录 Poria'
})
const intro = computed(() => {
  if (session.signingOut) return '正在结束登录会话，请稍候。'
  if (session.pendingLogout) return '认证服务尚未确认退出，原账号可能仍处于登录状态。请检查网络后重试。'
  if (errorMessage.value) return errorMessage.value
  if (signedOut.value) return '如需继续使用，请重新登录。'
  if (!context.value) return '正在连接认证服务，请稍候。'
  return isConsole.value ? '请输入平台账号，继续你的工作。' : '登录后将继续访问应用 ' + context.value.clientId
})

async function startLogin() {
  if (session.pendingLogout || session.signingOut || window.parent !== window) return
  signedOut.value = false
  context.value = null
  errorMessage.value = ''
  try {
    const request = await createAuthorization({ target: route.query.redirect })
    if (!session.pendingLogout && !signedOut.value) location.replace(authorizePath + '?' + request.query)
  } catch (error) {
    errorMessage.value = error.message || '请允许浏览器使用会话存储后重试'
  }
}

async function initialize() {
  if (window.parent !== window) {
    errorMessage.value = '请在浏览器中直接打开登录页'
    return
  }
  if (signedOut.value || session.pendingLogout) return
  const flow = route.query.flow
  try {
    if (flow === undefined) {
      const target = loginReturnPath(route.query.redirect)
      if (target && await session.restoreAfterReload()) return router.replace(target)
      if (!signedOut.value && !session.pendingLogout) return startLogin()
      return
    }
    if (typeof flow !== 'string' || !flow) throw new Error('登录请求无效')
    const data = await loginContext(flow)
    if (session.pendingLogout || signedOut.value) return
    resumeAuthorization(data)
    if (!data.allowedLoginTypes?.includes('ADMIN_PWD')) throw new Error('该应用不支持管理员账号登录')
    context.value = data
  } catch (error) {
    errorMessage.value = error.message || '该登录请求已过期，请重新登录'
  }
}

const formRef = ref()
const passwordDialog = ref()
const form = reactive({ username: '', password: '', verifyCode: '', randomStr: '' })
const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
  verifyCode: [{ required: true, message: '请输入验证码', trigger: 'blur' }]
}
const captchaInput = ref()
const submitting = ref(false)

async function submit() {
  if (session.pendingLogout || submitting.value || !form.randomStr) return
  submitting.value = true
  try {
    if (!(await formRef.value.validate().catch(() => false))) return
    let authorization
    try { authorization = resumeAuthorization(context.value) }
    catch (error) {
      errorMessage.value = error.message
      form.password = ''
      return
    }
    if (await login({ ...form }, route.query.flow, context.value.csrfToken) !== true) throw new Error('登录失败，请重试')
    form.password = ''
    if (!session.pendingLogout && !signedOut.value) location.replace(authorization)
  } catch (error) {
    if (session.pendingLogout || signedOut.value) return
    if (error.code === 602 || error.response?.data?.code === 602) {
      form.username = form.username.trim()
      form.password = ''
      form.verifyCode = ''
      form.randomStr = ''
      passwordDialog.value.open(form.username)
      return
    } else if (error.message?.includes('授权请求已失效') || error.response?.status === 403) {
      errorMessage.value = '登录请求已失效，请重新登录'
      form.password = ''
      return
    } else {
      ElMessage.error(credentialErrorMessage(error, '登录失败，请稍后重试'))
    }
    await captchaInput.value?.refresh()
  } finally {
    submitting.value = false
  }
}

// 登录验证码已经被消费，改密成功或取消后都换一张。
function resumeLogin() {
  form.password = ''
  formRef.value?.clearValidate()
  void captchaInput.value?.refresh()
}

// 其他标签页开始退出时中止本页的登录。服务端确认后仍需用户主动选择重新登录。
watch(() => session.pendingLogout, id => {
  if (!id || window.parent !== window) return
  clearAuthorization()
  signedOut.value = true
  errorMessage.value = ''
  context.value = null
  form.password = ''
}, { immediate: true })

onMounted(initialize)
onBeforeUnmount(() => { form.password = '' })
</script>

<style scoped>
:deep(.el-form-item) { margin-bottom: 26px; }
:deep(.el-form-item__label) { height: auto; margin-bottom: 8px; padding: 0; color: #363636; font-size: 14px; line-height: 20px; font-weight: 600; }
:deep(.el-input__wrapper) { min-height: 48px; padding: 0 15px; border-radius: 3px; background: var(--login-input-fill); box-shadow: 0 0 0 1px #e1e1e1 inset; transition: box-shadow .18s ease; }
:deep(.el-input__wrapper:hover) { box-shadow: 0 0 0 1px #a0a0a0 inset; }
:deep(.el-input__wrapper.is-focus) { box-shadow: 0 0 0 1px #303030 inset; }
:deep(.el-form-item__error) { padding-top: 6px; font-size: 12px; line-height: 16px; }
:deep(.el-input__inner) { color: #242424; font-size: 14px; }
:deep(.el-input__inner::placeholder) { color: #a0a0a0; }
/* 覆盖浏览器自动填充背景，保留账号和密码的自动填充功能。 */
:deep(.el-input__inner:-webkit-autofill) {
  -webkit-box-shadow: 0 0 0 1000px var(--login-input-fill, #fff) inset !important;
  box-shadow: 0 0 0 1000px var(--login-input-fill, #fff) inset !important;
  -webkit-text-fill-color: var(--el-input-text-color, #242424) !important;
  caret-color: var(--el-input-text-color, #242424);
}
:deep(.el-input__inner:autofill) {
  box-shadow: 0 0 0 1000px var(--login-input-fill, #fff) inset !important;
  -webkit-text-fill-color: var(--el-input-text-color, #242424) !important;
  caret-color: var(--el-input-text-color, #242424);
}
:deep(.captcha-item) { margin-bottom: 26px; }
.login-help { margin: 0 0 22px; color: #858585; font-size: 12px; line-height: 18px; }
</style>
