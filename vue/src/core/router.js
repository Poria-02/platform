import { createRouter, createWebHistory } from 'vue-router'
import { useSession } from './session'
import { loginReturnPath } from './oauth'
import { firstPagePath, flattenMenus, isPageMenu, pageFiles, pageFor } from './menu'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', name: 'login', component: () => import('@/views/login/index.vue'), meta: { public: true } },
    { path: '/oauth/callback', name: 'oauth-callback', component: () => import('@/views/oauth/callback/index.vue'), meta: { public: true } },
    { path: '/oauth/consent', name: 'oauth-consent', component: () => import('@/views/oauth/consent/index.vue'), meta: { public: true } },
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

// 本地 OIDC 资料授权验证页。生产构建不注册演示客户端。
if (import.meta.env.DEV) {
  router.addRoute({ path: '/oauth/miniapp', name: 'oauth-miniapp', component: () => import('@/views/oauth/miniapp/index.vue'), meta: { public: true } })
}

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

export function loginLocation(target, signedOut = false) {
  const query = {}
  const redirect = loginReturnPath(target)
  if (redirect) query.redirect = redirect
  if (signedOut) query.signedOut = '1'
  return { name: 'login', query }
}

router.beforeEach(async (to, from) => {
  const session = useSession()
  // 退出尚未确认时，旧的授权回调和历史地址都只能回到重试页。
  if (!session.authenticated && session.pendingLogout && window.parent === window &&
      (to.name !== 'login' || to.query.flow)) return loginLocation(to.fullPath, true)
  // 回调、同意页和认证服务发起的登录都必须先处理，不能被已有登录状态或动态菜单截走。
  if (to.meta.public) {
    if (to.name === 'login' && !to.query.flow && session.authenticated) return '/index'
    return true
  }
  if (!session.authenticated) return loginLocation(to.fullPath, session.signedOut)
  if (to.name === 'home') return true
  if (!session.menusReady) {
    try {
      installMenuRoutes(await session.ensureMenus())
      return { path: to.path, query: to.query, hash: to.hash, replace: true }
    } catch {
      if (!session.authenticated) return loginLocation(to.fullPath, session.signedOut)
      return to.path === '/index' ? true : '/index'
    }
  }
  if (from.meta.public && (to.name === 'not-found' || to.meta.available === false ||
      (to.name === 'profile' && !session.hasPermission('sys_user_profile')))) return '/index'
  return true
})

export default router
