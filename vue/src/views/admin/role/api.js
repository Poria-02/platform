import { http } from '@/core/http'
export const dataScopeOptions = config => http.get('/upms/role/data-scope-options', { ...config, silent: true })
export async function list({ current = 1, size = 10, roleName = '', roleCode = '' } = {}, config = {}) {
  const roles = await http.get('/upms/role/list', config) || []
  const filtered = roles.filter(role =>
    (!roleName || role.roleName?.includes(roleName)) && (!roleCode || role.roleCode?.includes(roleCode)))
  const start = (current - 1) * size
  return { records: filtered.slice(start, start + size), total: filtered.length }
}
export const create = data => http.post('/upms/role', data)
export const update = data => http.put('/upms/role', data)
export const remove = id => http.delete(`/upms/role/${id}`)
export const menuTree = () => http.get('/upms/menu/tree')
export const assignedMenuIds = roleId => http.get(`/upms/menu/tree/${roleId}`)
export const assignMenus = data => http.put('/upms/role/menu', { ...data, menuIds: Array.isArray(data.menuIds) ? data.menuIds.join(',') : data.menuIds })
export const departmentTree = () => http.get('/upms/dept/tree')
