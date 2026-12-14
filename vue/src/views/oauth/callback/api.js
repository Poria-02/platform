import { http } from '@/core/http'
import { createAuthorization, exchangeForm, silentAuthorization } from '@/core/oauth'

// 公开客户端不持有客户端密钥，首次登录和静默续期都用授权码与 PKCE 校验值换取令牌。
export function exchangeCode(request, code) {
  return http.post('/auth/plat/login', exchangeForm(request, code), {
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    skipToken: true,
    skipAuthRedirect: true,
    silent: true,
    oauthResponse: true
  })
}

export async function renewAccessToken() {
  const request = await createAuthorization({ silent: true })
  const code = await silentAuthorization(request)
  return exchangeCode(request, code)
}
