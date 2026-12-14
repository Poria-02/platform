import { http } from '@/core/http'

// 申请的客户端、授权范围和表单 state 都由认证服务按 flow 解析。
export function consentContext(flow) {
  return http.get('/auth/session/context', {
    params: { flow }, skipToken: true, skipAuthRedirect: true, silent: true
  })
}
