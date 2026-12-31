import { http } from '@/core/http'
import { fetchDictionary } from '@/core/dictionaries'

export const tree = (config = {}) => http.get('/upms/dept/tree', config)
export const parentOptions = () => http.get('/upms/dept/parent-options')
export const detail = id => http.get(`/upms/dept/detail/${id}`)
export const typeItems = () => fetchDictionary('dept_type')

function payload(data) {
  return {
    ...(data.deptId != null ? { deptId: data.deptId } : {}),
    name: data.name?.trim(),
    parentId: data.parentId,
    sort: data.sort ?? 0,
    type: data.type === '' || data.type == null ? null : Number(data.type),
    // 编辑时保留空字符串，表示主动清空关联编号。
    detailId: data.deptId != null ? data.detailId : data.detailId || null
  }
}

export const create = data => http.post('/upms/dept', payload(data))
export const update = data => http.put('/upms/dept', payload(data))
export const remove = id => http.delete(`/upms/dept/${id}`)
