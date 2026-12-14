// 只列出 Auth 实际启用的协议。历史字典中保留的 plat 等方式只在列表中提示迁移。
export const loginPolicies = [
  { value: 'MULTIPLE', label: '多端并存', hint: '同一账号可以同时保留多个登录会话。' },
  { value: 'SINGLE_CLIENT', label: '本客户端单端登录', hint: '同一账号在此客户端重新登录后，旧会话失效。' },
  { value: 'SINGLE', label: '全平台单端登录', hint: '同一账号重新登录后，所有客户端的旧会话失效。' },
  { value: 'LIMITED', label: '限制会话数', hint: '限制同一账号在本客户端同时保留的登录会话数。' }
]

export function grantLabel(grants) {
  return String(grants || '').split(',').map(value => ({
    authorization_code: '授权码 + PKCE',
    client_credentials: '客户端凭证',
    refresh_token: '刷新令牌',
    plat: '旧版 plat'
  }[value] || value || '—')).join(' / ')
}

export function clientForm(row = {}) {
  const policy = row.policy || {}
  const grants = String(row.authorizedGrantTypes || '').split(',')
  const machine = grants.includes('client_credentials')
  return {
    id: row.id,
    clientId: row.clientId || '',
    clientType: policy.clientType || (row.id || machine ? 'CONFIDENTIAL' : 'PUBLIC'),
    clientSecret: '',
    grant: machine ? 'client_credentials' : 'authorization_code',
    scope: row.scope || 'server',
    redirects: (row.webServerRedirectUri || '').split(',').join('\n'),
    autoapprove: row.autoapprove === 'true',
    accessTokenValidity: row.accessTokenValidity ?? 900,
    refresh: grants.includes('refresh_token') && !machine && policy.clientType !== 'PUBLIC',
    refreshTokenValidity: row.refreshTokenValidity ?? 604800,
    allowedLoginTypes: policy.allowedLoginTypes?.length ? [...policy.allowedLoginTypes] : ['ADMIN_PWD'],
    ssoEnabled: policy.ssoEnabled ?? true,
    returnUserInfo: policy.returnUserInfo ?? false,
    loginPolicy: policy.loginPolicy || 'MULTIPLE',
    maxSessions: policy.maxSessions ?? 1,
    idleTimeout: policy.idleTimeout ?? 1800,
    maxSessionTime: policy.maxSessionTime ?? 28800
  }
}

export function redirectList(value) {
  return value.split(/\r?\n/).map(uri => uri.trim()).filter(Boolean)
}

export function validRedirect(value) {
  if (!/^https?:\/\/[^/]/i.test(value) || /[\s*,#\\]/.test(value)) return false
  try {
    const url = new URL(value)
    const authority = value.split(/[/?]/)[2]
    if (authority.includes('@') || authority.endsWith(':') || url.port === '0') return false
    return url.protocol === 'https:' || /^(?:localhost|127\.0\.0\.1|\[::1\])(?::\d+)?$/i.test(authority)
  } catch { return false }
}

// 只提交可编辑字段。机器凭证不携带用户登录配置，公开客户端不携带密钥或刷新令牌。
export function clientPayload(form) {
  const confidential = form.clientType === 'CONFIDENTIAL'
  const interactive = form.grant === 'authorization_code'
  const refresh = confidential && interactive && form.refresh
  const policy = {
    clientType: form.clientType,
    allowedLoginTypes: interactive ? form.allowedLoginTypes : [],
    ssoEnabled: interactive && form.ssoEnabled,
    returnUserInfo: interactive && form.returnUserInfo,
    loginPolicy: interactive ? form.loginPolicy : 'MULTIPLE',
    maxSessions: interactive && form.loginPolicy === 'LIMITED' ? form.maxSessions : 1,
    idleTimeout: interactive ? form.idleTimeout : 1800,
    maxSessionTime: interactive ? form.maxSessionTime : 28800
  }
  return {
    id: form.id,
    clientId: form.clientId.trim(),
    clientSecret: confidential && form.clientSecret ? form.clientSecret : undefined,
    authorizedGrantTypes: form.grant + (refresh ? ',refresh_token' : ''),
    scope: form.scope.split(',').map(scope => scope.trim()).join(','),
    webServerRedirectUri: interactive ? redirectList(form.redirects).join(',') : '',
    autoapprove: String(interactive && form.autoapprove),
    accessTokenValidity: form.accessTokenValidity,
    refreshTokenValidity: refresh ? form.refreshTokenValidity : null,
    additionalInformation: JSON.stringify(policy)
  }
}
