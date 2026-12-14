// 业务令牌和用户信息只保存在当前页面内存，重载后由认证中心的 Cookie 恢复登录。
let currentSession = null
const recoveryKey = 'poria.console.reload'
export const activityKey = id => 'poria.console.activity.' + id

// 每个未确认的退出只记录公开的会话编号。重试使用当前 Cookie 和新获取的 CSRF，不保留旧令牌。
export const pendingLogoutPrefix = 'poria.console.logout.'
const localPending = new Set()

export function markLogoutPending(id) {
  try { localStorage.setItem(pendingLogoutPrefix + id, '1') }
  catch {
    localPending.add(id)
    try { sessionStorage.setItem(pendingLogoutPrefix + id, '1') } catch { /* 存储不可用时保留本页状态。 */ }
  }
}

export function pendingLogoutId() {
  for (const name of ['localStorage', 'sessionStorage']) {
    try {
      const storage = name === 'localStorage' ? localStorage : sessionStorage
      const key = Object.keys(storage).find(key => key.startsWith(pendingLogoutPrefix))
      if (key) return key.slice(pendingLogoutPrefix.length)
    } catch { /* 继续检查当前标签页。 */ }
  }
  return localPending.values().next().value || ''
}

export function isLogoutPending(id) {
  if (localPending.has(id)) return true
  try { if (localStorage.getItem(pendingLogoutPrefix + id)) return true } catch { /* 继续检查当前标签页。 */ }
  try { return Boolean(sessionStorage.getItem(pendingLogoutPrefix + id)) } catch { return false }
}

export function confirmLogout(id) {
  localPending.delete(id)
  try { localStorage.removeItem(pendingLogoutPrefix + id) } catch { /* 已确认，仅清理可用的存储。 */ }
  try { sessionStorage.removeItem(pendingLogoutPrefix + id) } catch { /* 已确认，仅清理可用的存储。 */ }
}

export function lastActivity(session) {
  const shared = Number(localStorage.getItem(activityKey(session.idleId))) || 0
  return Math.max(session.lastActivityAt || 0, shared)
}

export function sessionIsIdle(session, now = Date.now()) {
  return now - lastActivity(session) >= session.idleTimeout
}

// 仅接收公开客户端的标准换码结果，避免把完整认证对象及其他凭据带入业务页面。
export function tokenDetails(data, now = Date.now()) {
  const user = data?.user_info
  const seconds = Number(data?.expires_in)
  if (typeof data?.access_token !== 'string' || !data.access_token || !Number.isFinite(seconds) || seconds <= 0) {
    throw new Error('认证服务未返回有效的访问令牌')
  }
  if (!user?.sessionId || user.id == null || !user.username || !Array.isArray(user.authorities)) {
    throw new Error('认证服务未返回完整的用户信息')
  }
  const expiresAt = now + seconds * 1000
  return {
    accessToken: data.access_token,
    expiresAt,
    refreshAt: expiresAt - Math.min(60000, seconds * 100),
    idleId: user.sessionId,
    idleTimeout: (user.idleTimeoutSeconds > 0 ? user.idleTimeoutSeconds : 1800) * 1000,
    authorizationId: user.authorizationId,
    userId: user.id,
    username: user.username,
    name: user.name,
    avatar: user.avatar,
    departmentId: user.orgId ?? null,
    loginType: user.loginType,
    roles: user.roles || [],
    permissions: user.authorities.filter(value => typeof value === 'string')
  }
}

export function readSession() {
  return currentSession
}

export function saveSession(session) {
  currentSession = session
  try { sessionStorage.setItem(recoveryKey, session.idleId) } catch { /* 无法记录时下次访问走普通授权。 */ }
}

// 只有刷新已有的业务页才试用原会话，标记是无凭据的会话编号，不包含令牌和用户资料。
export function takeReloadSession(navigationType = performance.getEntriesByType('navigation')[0]?.type) {
  const id = sessionStorage.getItem(recoveryKey)
  sessionStorage.removeItem(recoveryKey)
  return navigationType === 'reload' && id && localStorage.getItem(activityKey(id)) ? id : null
}

export function initializePageSession() {
  // 升级时移除旧版本写入的令牌和菜单，不触碰跳转授权前保留的 PKCE 校验值。
  try {
    sessionStorage.removeItem('poria.console.session')
    sessionStorage.removeItem('poria.console.menus')
  } catch { /* 登录页负责提示浏览器存储不可用。 */ }
}

export function clearSession(sessionId) {
  currentSession = null
  try { sessionStorage.removeItem(recoveryKey) } catch { /* 存储不可用时仍须清理内存令牌。 */ }
  if (sessionId) {
    try { localStorage.removeItem(activityKey(sessionId)) } catch { /* 其他页面将通过认证服务确认会话失效。 */ }
  }
}
