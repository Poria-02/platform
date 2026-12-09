import { http } from '@/core/http'
export const list = (_params, config = {}) => http.get('/upms/route/list', config)
export const detail = id => http.get(`/upms/route/detail/${id}`)
export const create = data => http.post('/upms/route/addOrUpdate', data, { responseEnvelope: true })
export const update = data => http.post('/upms/route/addOrUpdate', data, { responseEnvelope: true })
export const remove = id => http.delete(`/upms/route/delete/${id}`, { responseEnvelope: true })
export const refresh = () => http.put('/upms/route/refresh')
