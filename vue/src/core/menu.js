import { fetchMyMenus } from '@/views/admin/menu/api'

// OAuth 页面由静态路由注册，排除后开发环境的资料授权测试页不会被业务菜单打入生产包。
const pages = import.meta.glob(['/src/views/**/index.vue', '!/src/views/oauth/**'])
const pageApis = import.meta.glob(['/src/views/**/api.js', '!/src/views/oauth/**'])

// 兼容这三项消息菜单已有的路径，优先使用原路径对应的页面。
const messagePageDirectories = {
  '模板管理': '/message/template',
  '短信发送记录': '/message/log/sms',
  '微信发送记录': '/message/log/wx'
}

export function isExternal(path) {
  return /^https?:\/\//i.test(path || '')
}

export function resolveMenuPath(rawPath, parentPath = '') {
  const path = String(rawPath ?? '').trim()
  if (!path) return ''
  if (isExternal(path)) return path
  if (path === '/') return '/'
  if (!/^\/?[A-Za-z0-9_-]+(?:\/[A-Za-z0-9_-]+)*\/?$/.test(path)) return ''
  const base = parentPath.startsWith('/') && parentPath !== '/' ? parentPath : ''
  return (path.startsWith('/') ? path : `${base}/${path}`).replace(/\/$/, '')
}

export function normalizeMenus(items, parentPath = '') {
  return (Array.isArray(items) ? items : [])
    .filter(item => String(item.delFlag ?? '0') !== '1')
    .map(item => {
      const path = resolveMenuPath(item.path, parentPath)
      const base = path && !isExternal(path) ? path : parentPath
      return {
        ...item,
        path,
        id: item.id ?? item.menuId,
        title: item.name || item.label || '未命名菜单',
        children: normalizeMenus(item.children, base)
      }
    })
    .sort((left, right) => Number(left.sort ?? 0) - Number(right.sort ?? 0))
}

export function flattenMenus(items) {
  return (items || []).flatMap(item => [item, ...flattenMenus(item.children)])
}

export function isButtonMenu(item, typeChoices) {
  // 菜单树由后端标记按钮，编辑中的类型以当前选择为准。
  if (!typeChoices) return item.button === true
  return typeChoices.some(option => option.key === 'button' && String(option.value) === String(item.type))
}

export function isPageMenu(item) {
  return !isButtonMenu(item) && item.path && item.path !== '/' && !isExternal(item.path) && !/^\/(login|oauth)(\/|$)/i.test(item.path)
}

export function pageFiles(path, title = '') {
  let directory = path.endsWith('/index') ? path.slice(0, -6) : path
  if ((!pages['/src/views' + directory + '/index.vue'] || !pageApis['/src/views' + directory + '/api.js']) && Object.hasOwn(messagePageDirectories, title)) {
    directory = messagePageDirectories[title]
  }
  return {
    view: `src/views${directory}/index.vue`,
    api: `src/views${directory}/api.js`
  }
}

export function pageFor(path, title = '') {
  const { view, api } = pageFiles(path, title)
  return pages[`/${view}`] && pageApis[`/${api}`] ? pages[`/${view}`] : null
}

export function firstPagePath(items) {
  for (const item of items || []) {
    if (isButtonMenu(item)) continue
    if (isPageMenu(item) && pageFor(item.path, item.title)) return item.path
    const nested = firstPagePath(item.children)
    if (nested) return nested
  }
  return ''
}

export async function fetchMenus() {
  return normalizeMenus(await fetchMyMenus())
}

export function consoleMenus(menus) {
  return menus.filter(item => item.path !== '/index' && !isButtonMenu(item))
}
