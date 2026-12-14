import { flattenMenus, isButtonMenu, isExternal, normalizeMenus, pageFiles, pageFor, resolveMenuPath } from '@/core/menu'

const fixedPages = new Set(['/index', '/functions/index', '/profile/index'])
const sameId = (a, b) => String(a) === String(b)
const platformFor = (form, original) => form.platform?.trim() || original?.trim() || 'admin'
const hasPages = node => node?.children?.some(child => !isButtonMenu(child))

export function parentOptions(tree, form, originalPlatform) {
  const platform = platformFor(form, originalPlatform)
  function options(nodes) {
    return nodes.filter(node => !sameId(node.id, form.menuId) && !isButtonMenu(node) && node.platform === platform)
      .map(node => ({ id: node.id, name: node.name, children: options(node.children || []) }))
  }
  return [{ id: -1, name: '顶级菜单', children: options(tree) }]
}

export function isDirectory(tree, row) {
  if (isButtonMenu(row)) return false
  const item = flattenMenus(tree).find(node => sameId(node.id, row.id))
  return !row.path?.trim() || row.path.trim() === '/' || Boolean(hasPages(item))
}

export function inspectMenu(tree, form, originalPlatform, typeChoices) {
  const result = { error: '', field: '', path: '', warning: '' }
  const invalid = (field, error) => ({ ...result, field, error })
  if (!typeChoices.some(option => String(option.value) === String(form.type))) {
    return invalid('type', '请选择有效的菜单类型')
  }
  const platform = platformFor(form, originalPlatform)
  const byId = new Map(flattenMenus(tree).map(node => [String(node.id), node]))
  const current = byId.get(String(form.menuId))
  const button = isButtonMenu(form, typeChoices)
  const parents = []
  const visited = new Set([String(form.menuId)])
  let parentId = form.parentId
  while (!sameId(parentId, -1)) {
    const parent = byId.get(String(parentId))
    if (!parent || isButtonMenu(parent)) return invalid('parentId', '请选择有效的上级菜单')
    if (visited.has(String(parentId))) return invalid('parentId', '上级菜单不能是自身或下级')
    if (parent.platform !== platform) return invalid('parentId', '请选择同一平台的上级菜单')
    visited.add(String(parentId))
    parents.unshift(parent)
    parentId = parent.parentId
  }
  if (current?.children?.some(child => child.platform !== platform)) {
    return invalid('platform', '下级菜单与当前菜单必须属于同一平台')
  }
  if (button) {
    if (!parents.length) return invalid('parentId', '按钮请选择所属菜单')
    if (current?.children?.length) return invalid('type', '存在下级的菜单不能改为按钮')
    if (!form.permission?.trim()) return invalid('permission', '请填写按钮权限标识')
  } else {
    let base = ''
    for (const parent of parents) {
      const path = resolveMenuPath(parent.path, base)
      if (path && !isExternal(path)) base = path
    }
    const raw = form.path?.trim() || ''
    result.path = resolveMenuPath(raw, base)
    if (raw && !result.path) return invalid('path', '路由只能包含字母、数字、下划线、短横线和路径分隔符')
    if (!form.directory && (!result.path || result.path === '/')) return invalid('path', '请填写页面路由')
    if (isExternal(raw)) {
      try { new URL(raw) } catch { return invalid('path', '外部链接地址无效') }
    }

    // 与实际导航共用路径展开和文件映射，移动目录时校验整个分支。
    const branch = flattenMenus(normalizeMenus([{ ...form, platform, children: current?.children || [] }], base))
    const affected = new Set(branch.map(node => String(node.id)))
    const existing = flattenMenus(normalizeMenus(tree))
    const routes = new Set(existing.filter(node => node.platform === platform && !affected.has(String(node.id))
      && !isButtonMenu(node) && node.path && !isExternal(node.path)).map(node => node.path.toLowerCase()))
    const previousPaths = new Map(existing.map(node => [String(node.id), node.path]))
    for (const node of branch) {
      if (isButtonMenu(node) || !node.path || node.path === '/' || isExternal(node.path)) continue
      const key = node.path.toLowerCase()
      if (key === '/login') return invalid('path', '登录地址不能用作菜单路由')
      if (routes.has(key)) return invalid('path', '同一平台存在重复路由 ' + node.path)
      routes.add(key)
      const directory = node === branch[0] ? form.directory : hasPages(node)
      if (platform !== 'admin' || directory || fixedPages.has(node.path)) continue
      if (node !== branch[0] && previousPaths.get(String(node.id)) === node.path) continue
      if (!pageFor(node.path, node.title)) {
        const files = pageFiles(node.path, node.title)
        return invalid('path', node.path + ' 无法打开，请检查 ' + files.view + ' 和 ' + files.api)
      }
    }
    if (form.directory && !hasPages(current)) result.warning = '目录需添加并授权下级页面后才有可用入口'
    if (result.path === '/index') result.warning = '工作台使用固定入口，侧栏不会重复显示该菜单'
  }
  if (current && !sameId(current.parentId, form.parentId)) {
    result.warning = [result.warning, '移动后请在角色管理中核对新上级的授权。'].filter(Boolean).join(' ')
  }
  if (!form.name?.trim()) return invalid('name', '请填写菜单名称')
  return result
}
