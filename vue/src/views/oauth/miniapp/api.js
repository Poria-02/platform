import { http } from '@/core/http'
import { authorizePath, consumeCallback, createAuthorization } from '@/core/oauth'
import { exchangeCode } from '@/views/oauth/callback/api'
import { logout } from '@/views/login/api'

// 开发环境用独立的公开客户端验证 OIDC 资料授权。此处只使用 UserInfo，不将令牌交给管理台。
const app = { id: 'miniapp', scope: 'openid profile', callback: '/oauth/miniapp' }

export async function startAuthorization() {
  const request = await createAuthorization({}, app)
  return authorizePath + '?' + request.query
}

export async function readProfile(result) {
  const { request, code } = consumeCallback(result, app)
  const grant = await exchangeCode(request, code)
  if (grant.user_info || grant.refresh_token || grant.scope?.split(' ').includes('server')) {
    throw new Error('授权范围异常，请检查 miniapp 配置')
  }
  const profile = await http.get('/auth/userinfo', {
    headers: { Authorization: 'Bearer ' + grant.access_token },
    skipToken: true, skipAuthRedirect: true, silent: true, oidcUserInfo: true
  })
  return { id: profile.sub, username: profile.preferred_username, signOut: () => logout(grant.access_token) }
}
