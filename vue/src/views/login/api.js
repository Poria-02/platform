import { http } from '@/core/http'
import { passwordRule } from '@/core/password'
import { encryptForAuth } from './crypto'

// 会话端点使用同源 HttpOnly Cookie，避免触发业务 API 的自动续期和重试。
const sessionRequest = { skipToken: true, skipAuthRedirect: true, silent: true }

export function loginContext(flow) {
  return http.get('/auth/session/context', { ...sessionRequest, params: { flow } })
}

export async function login(credentials, flow, csrfToken) {
  const [username, password] = await Promise.all([
    encryptForAuth(credentials.username.trim()),
    encryptForAuth(credentials.password)
  ])
  return http.post('/auth/session/login', {
    flow, username, password,
    loginType: 'ADMIN_PWD',
    verifyCode: credentials.verifyCode,
    randomStr: credentials.randomStr
  }, { ...sessionRequest, headers: { 'X-CSRF-TOKEN': csrfToken } })
}

export async function updateExpiredPassword({ username, password, newpassword1, randomStr, verifyCode }) {
  const encrypted = await Promise.all([
    encryptForAuth(username.trim()),
    encryptForAuth(password),
    encryptForAuth(newpassword1)
  ])
  return http.put('/upms/user/pwd/update', {
    username: encrypted[0],
    password: encrypted[1],
    newpassword1: encrypted[2],
    randomStr,
    verifyCode
  }, sessionRequest)
}

// 凭据提交失败时仅展示约定的提示，不向界面透传请求体、校验异常和服务端堆栈。
const credentialMessages = new Set([
  '验证码错误或已失效', '用户名或密码错误', '账号或原密码错误，或当前无法修改密码',
  '新密码不能与原密码相同', passwordRule.message, '暂时无法修改密码，请稍后重试'
])

export function credentialErrorMessage(error, fallback) {
  const message = error.response?.data?.msg
  if (credentialMessages.has(message)) return message
  if (message === '系统验证为弱密码,请重新修改') return '新密码强度不足，请更换密码'
  if (error.code === 401 || error.response?.data?.code === 401) return '用户名或密码错误'
  if (error.code === 'ERR_NETWORK') return '网络连接失败，请检查网络后重试'
  if (['ECONNABORTED', 'ETIMEDOUT'].includes(error.code)) return '请求超时，请稍后重试'
  return fallback
}

export async function captcha(randomStr, config = {}) {
  const blob = await http.get('/code', { ...config, params: { randomStr }, responseType: 'blob', headers: { Accept: 'text/plain' }, ...sessionRequest })
  if (!blob.type.startsWith('image/')) throw new Error('验证码服务暂不可用')
  return blob
}

export function reportActivity(accessToken) {
  return http.post('/auth/session/activity', null, {
    ...sessionRequest, headers: { Authorization: 'Bearer ' + accessToken }
  })
}

export async function logout(accessToken, expectedSessionId) {
  const context = await loginContext()
  if (!context?.csrfToken) throw new Error('未能获取退出凭据')
  const headers = { 'X-CSRF-TOKEN': context.csrfToken }
  if (accessToken) headers.Authorization = 'Bearer ' + accessToken
  // 重试时浏览器可能已绑定另一账号，只允许注销最初发起退出的会话。
  if (expectedSessionId) headers['X-Expected-Session-Id'] = expectedSessionId
  const confirmed = await http.post('/auth/session/logout', null, { ...sessionRequest, headers })
  if (confirmed !== true) throw new Error('认证服务尚未确认退出')
  return confirmed
}
