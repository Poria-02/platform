import { sessionIsIdle, tokenDetails } from './token.js'

function refreshIsRejected(error) {
  return error.refreshRejected || [400, 401, 403].includes(error.response?.status) ||
    (error.response?.status === 200 && error.code !== undefined)
}

// 定时续期、并发业务请求和 401 重试共用一次静默授权。退出后晚到的结果不能覆盖新会话。
export function createTokenRefresher({ getSession, setSession, requestRefresh, expireSession }) {
  let pending

  return async function ensureAccessToken({ force = false, failedToken } = {}) {
    const current = getSession()
    if (!current) return null
    const expiredError = () => Object.assign(new Error('登录已失效，请重新登录'), { sessionExpired: true })
    if (sessionIsIdle(current)) {
      await expireSession(current.idleId)
      throw expiredError()
    }
    if (failedToken && failedToken !== current.accessToken) return current.accessToken
    if (!force && Date.now() < current.refreshAt) return current.accessToken
    if (pending) return pending

    pending = requestRefresh().then(response => {
      if (getSession() !== current) throw expiredError()
      let tokens
      try { tokens = tokenDetails(response) }
      catch (error) { error.refreshRejected = true; throw error }
      // 其他标签切换了登录账号时，不得在新身份下重放原页面的操作。
      if (tokens.idleId !== current.idleId || tokens.userId !== current.userId || sessionIsIdle(current)) {
        throw Object.assign(expiredError(), { refreshRejected: true })
      }
      setSession({ ...current, ...tokens })
      return tokens.accessToken
    }).catch(async error => {
      if (getSession() === current && refreshIsRejected(error)) {
        await expireSession(current.idleId)
        error.sessionExpired = true
      }
      throw error
    }).finally(() => { pending = null })
    return pending
  }
}
