import { http } from '@/core/http'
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

export async function updateExpiredPassword({ username, password, newpassword1 }) {
  const encrypted = await Promise.all([
    encryptForAuth(username.trim()),
    encryptForAuth(password),
    encryptForAuth(newpassword1)
  ])
  return http.put('/upms/user/pwd/update', {
    username: encrypted[0],
    password: encrypted[1],
    newpassword1: encrypted[2]
  }, sessionRequest)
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

export async function logout(accessToken) {
  const context = await loginContext()
  if (!context?.csrfToken) throw new Error('未能获取退出凭据')
  const headers = { 'X-CSRF-TOKEN': context.csrfToken }
  if (accessToken) headers.Authorization = 'Bearer ' + accessToken
  return http.post('/auth/session/logout', null, { ...sessionRequest, headers })
}
