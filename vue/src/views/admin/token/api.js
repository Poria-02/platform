import { http } from '@/core/http'

// 管理接口只使用授权编号，列表和 URL 均无需携带被管理用户的令牌。
export const list = (params, config = {}) => http.get('/upms/token/page', { ...config, params })
export const remove = id => http.delete('/upms/token/' + encodeURIComponent(id))
