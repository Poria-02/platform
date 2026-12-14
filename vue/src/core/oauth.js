// 一个标签页只保留一次交互授权。静默续期的校验值只存在发起页内存中。
const transactionKey = 'poria.console.authorization'
const transactionLifetime = 10 * 60 * 1000
const apiPrefix = (import.meta.env?.VITE_API_PREFIX || '/api').replace(/\/$/, '')
export const authorizePath = apiPrefix + '/auth/plat/authorize'
export const clientId = import.meta.env?.VITE_AUTH_CLIENT_ID || 'admin-web'
const consoleApp = { id: clientId, scope: import.meta.env?.VITE_AUTH_SCOPE || 'server', callback: '/oauth/callback' }
const messageType = 'poria.oauth.callback'

export function loginReturnPath(target) {
  if (typeof target !== 'string') return ''
  const path = target.split(/[?#]/, 1)[0]
  if (!/^\/[\w-]+(?:\/[\w-]+)*\/?$/.test(path) || /^\/(login|oauth)(\/|$)/i.test(path)) return ''
  return target
}

function base64Url(bytes) {
  return btoa(String.fromCharCode(...bytes)).replaceAll('+', '-').replaceAll('/', '_').replace(/=+$/, '')
}

function nonce() {
  return base64Url(crypto.getRandomValues(new Uint8Array(32)))
}

// S256 只把挑战值带到授权页，校验值仅在换码的 POST 表单中提交。
export async function createAuthorization({ silent = false, target = '' } = {}, app = consoleApp) {
  if (!globalThis.crypto?.subtle) throw new Error('当前环境不支持安全登录，请使用 HTTPS 或 localhost 访问')
  const verifier = nonce()
  const hash = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(verifier))
  const state = nonce()
  const redirectUri = location.origin + app.callback
  const query = new URLSearchParams({
    response_type: 'code', client_id: app.id, redirect_uri: redirectUri, scope: app.scope,
    state, code_challenge: base64Url(new Uint8Array(hash)), code_challenge_method: 'S256'
  })
  if (app.scope.split(/\s+/).includes('openid')) query.set('nonce', nonce())
  if (silent) query.set('prompt', 'none')
  const request = { clientId: app.id, verifier, state, redirectUri, target: loginReturnPath(target), createdAt: Date.now(), query: query.toString() }
  if (!silent) {
    try { sessionStorage.setItem(transactionKey, JSON.stringify(request)) }
    catch { throw new Error('请允许浏览器使用会话存储后重试') }
  }
  return request
}

export function clearAuthorization() {
  try { sessionStorage.removeItem(transactionKey) } catch { /* 禁用存储的浏览器无法保存授权请求。 */ }
}

function pendingAuthorization(state) {
  let request
  try { request = JSON.parse(sessionStorage.getItem(transactionKey)) } catch { clearAuthorization() }
  const age = Date.now() - request?.createdAt
  if (!request || !Number.isFinite(age) || age < 0 || age >= transactionLifetime) {
    clearAuthorization()
    throw new Error('登录请求已失效，请重新登录')
  }
  if (!state || request.state !== state) throw new Error('授权状态不匹配，请重新登录')
  return request
}

// 登录前仅信任服务端保存的原请求。管理台还必须与本标签页发起的 PKCE 事务一致。
export function resumeAuthorization(context) {
  const query = new URLSearchParams(context?.authorizeQuery)
  const matches = (key, value) => query.getAll(key).length === 1 && query.get(key) === value
  if (!context?.clientId || !context.csrfToken || !context.state || typeof context.authorizeQuery !== 'string' ||
      !matches('client_id', context.clientId) ||
      !matches('response_type', 'code') || !matches('state', context.state)) {
    throw new Error('登录请求无效，请重新发起授权')
  }
  if (context.clientId === clientId) {
    const request = pendingAuthorization(context.state)
    const expected = new URLSearchParams(request.query)
    if (query.size !== expected.size || !Array.from(expected).every(([key, value]) => matches(key, value))) {
      throw new Error('授权参数已改变，请重新登录')
    }
    return authorizePath + '?' + request.query
  }
  // 服务端按原始查询串识别恢复请求，避免把其他应用的 %20 重新编码为 +。
  return authorizePath + '?' + context.authorizeQuery
}

function authorizationCode(result) {
  if (result.error || typeof result.code !== 'string' || !result.code) {
    const denied = result.error === 'access_denied'
    const error = new Error(denied ? '已取消本次授权' : '授权未完成，请重新登录')
    error.refreshRejected = ['login_required', 'consent_required', 'interaction_required', 'access_denied'].includes(result.error)
    throw error
  }
  return result.code
}

// 匹配后先消费 state，再处理授权错误或换码，重复回调不能复用 verifier。
export function consumeCallback(result, app = consoleApp) {
  const request = pendingAuthorization(result.state)
  if (request.clientId !== app.id || request.redirectUri !== location.origin + app.callback) {
    throw new Error('回调与发起登录的应用不匹配')
  }
  clearAuthorization()
  return { request, code: authorizationCode(result) }
}

export function exchangeForm(request, code) {
  return new URLSearchParams({
    grant_type: 'authorization_code', client_id: request.clientId, code,
    redirect_uri: request.redirectUri, code_verifier: request.verifier
  })
}

export function replyToParent({ code, state, error }) {
  window.parent.postMessage({ type: messageType, code, state, error }, location.origin)
}

// 隐藏页只回传一次性授权结果。父窗口校验来源、窗口和 state 后自行换码。
export function silentAuthorization(request) {
  return new Promise((resolve, reject) => {
    const frame = document.createElement('iframe')
    frame.hidden = true
    frame.title = '会话续期'
    const timer = setTimeout(() => {
      cleanup()
      reject(new Error('登录续期超时，请稍后重试'))
    }, 15000)
    function cleanup() {
      clearTimeout(timer)
      window.removeEventListener('message', receive)
      frame.remove()
    }
    function receive({ origin, source, data }) {
      if (origin !== location.origin || source !== frame.contentWindow ||
          data?.type !== messageType || data.state !== request.state) return
      cleanup()
      try { resolve(authorizationCode(data)) }
      catch (error) { reject(error) }
    }
    window.addEventListener('message', receive)
    frame.src = authorizePath + '?' + request.query
    document.body.appendChild(frame)
  })
}
