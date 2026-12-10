import { createRouter, createWebHistory } from 'vue-router'
import { useSession } from './session'
import { firstPagePath, flattenMenus, isPageMenu, pageFiles, pageFor } from './menu'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', name: 'login', component: () => import('@/views/login/index.vue'), meta: { public: true } },
    {
      path: '/', name: 'console', component: () => import('@/layout/ConsoleLayout.vue'), redirect: '/index',
      children: [
        { path: 'index', name: 'home', component: () => import('@/views/index/index.vue'), meta: { title: '工作台' } },
        { path: 'functions/index', name: 'functions', component: () => import('@/views/functions/index.vue'), meta: { title: '全部功能' } },
        { path: 'profile/index', name: 'profile', component: () => import('@/views/profile/index.vue'), meta: { title: '个人中心' } }
      ]
    },
    { path: '/:pathMatch(.*)*', name: 'not-found', component: () => import('@/views/not-found/index.vue') }
  ]
})

const installed = new Set()

export function installMenuRoutes(menus) {
  for (const menu of flattenMenus(menus)) {
    if (!isPageMenu(menu) || ['/index', '/functions/index', '/profile/index'].includes(menu.path) || installed.has(menu.path)) continue
    const component = pageFor(menu.path, menu.title)
    const redirect = component ? '' : firstPagePath(menu.children)
    const route = {
      path: menu.path.slice(1),
      name: `menu:${menu.path}`,
      meta: { title: menu.title, icon: menu.icon, menuPath: menu.path, available: Boolean(component || redirect), expectedFiles: pageFiles(menu.path, menu.title) },
      ...(redirect ? { redirect } : { component: component || (() => import('@/views/not-found/index.vue')) })
    }
    router.addRoute('console', route)
    installed.add(menu.path)
  }
}

export function clearMenuRoutes() {
  for (const path of installed) router.removeRoute(`menu:${path}`)
  installed.clear()
}

// 站内菜单使用静态路径段。查询参数和锚点随目标页恢复。
export function loginReturnPath(target) {
  if (typeof target !== 'string') return ''
  const path = target.split(/[?#]/, 1)[0]
  if (!/^\/[\w-]+(?:\/[\w-]+)*\/?$/.test(path) || /^\/login\/?$/i.test(path)) return ''
  return target
}

export function loginLocation(target) {
  const redirect = loginReturnPath(target)
  return redirect ? { name: 'login', query: { redirect } } : { name: 'login' }
}

router.beforeEach(async (to, from) => {
  const session = useSession()
  if (to.meta.public) return session.authenticated ? '/index' : true
  if (!session.authenticated) return loginLocation(to.fullPath)
  if (to.name === 'home') return true
  if (!session.menusReady) {
    try {
      installMenuRoutes(await session.ensureMenus())
      return { path: to.path, query: to.query, hash: to.hash, replace: true }
    } catch {
      if (!session.authenticated) return loginLocation(to.fullPath)
      return to.path === '/index' ? true : '/index'
    }
  }
  if (from.name === 'login' && (to.name === 'not-found' || to.meta.available === false ||
      (to.name === 'profile' && !session.hasPermission('sys_user_profile')))) return '/index'
  return true
})

export default router
