import { defineStore } from 'pinia'
import { watch } from 'vue'
import { ElMessage } from 'element-plus/es/components/message/index.mjs'
import { logout } from '@/views/login/api'
import { renewAccessToken } from '@/views/oauth/callback/api'
import { clearAuthorization } from './oauth'
import { fetchMenus } from './menu'
import { activityKey, clearSession, lastActivity, readSession, saveSession, takeReloadSession, tokenDetails } from './token'
import { createTokenRefresher } from './refresh'
import { invalidateDictionaries } from './dictionaries'

const refreshers = new WeakMap()

export const useSession = defineStore('session', {
  state: () => ({
    current: readSession(),
    signingOut: false,
    signedOut: false,
    menus: [],
    menusReady: false,
    menuError: '',
    menusLoading: null
  }),
  getters: {
    authenticated: state => Boolean(state.current?.accessToken),
    displayName: state => state.current?.name || state.current?.username || '管理员',
    permissions: state => state.current?.permissions || []
  },
  actions: {
    hasPermission(permission) {
      return !permission || this.permissions.includes(permission)
    },
    signIn(data) {
      const current = tokenDetails(data)
      invalidateDictionaries()
      refreshers.delete(this)
      this.signedOut = false
      this.current = { ...current, lastActivityAt: lastActivity(current) || Date.now() }
      saveSession(this.current)
      this.menus = []
      this.menusReady = false
      this.menuError = ''
      this.menusLoading = null
    },
    async restoreAfterReload() {
      const id = takeReloadSession()
      if (!id) return false
      let data
      try { data = await renewAccessToken() }
      catch (error) {
        if (error.refreshRejected) return false
        throw error
      }
      if (!localStorage.getItem(activityKey(id)) || data.user_info?.sessionId !== id) {
        throw new Error('登录账号已变化，请重新登录')
      }
      this.signIn(data)
      return true
    },
    async ensureAccessToken(options) {
      if (!refreshers.has(this)) {
        refreshers.set(this, createTokenRefresher({
          getSession: () => this.current,
          setSession: current => { this.current = current; saveSession(current) },
          requestRefresh: renewAccessToken,
          expireSession: id => this.expireSession(id)
        }))
      }
      return refreshers.get(this)(options)
    },
    async expireSession(id) {
      if (!this.current || this.current.idleId !== id) return
      // 被动失效时仅清理旧会话，避免误退出其他标签页刚登录的新账号。
      this.clearLocal()
      await this.redirectToLogin()
    },
    async redirectToLogin(rememberTarget = true) {
      const { default: router, clearMenuRoutes, loginLocation } = await import('./router')
      if (this.current) return
      clearMenuRoutes()
      const route = router.currentRoute.value
      if (route.name !== 'login') await router.replace(loginLocation(rememberTarget ? route.fullPath : '', true))
    },
    async ensureMenus({ force = false } = {}) {
      const sessionId = this.current?.idleId
      if (!sessionId) return []
      if (force) this.menusReady = false
      if (this.menusReady) return this.menus
      if (!this.menusLoading) {
        const operation = fetchMenus().then(menus => {
          if (this.current?.idleId !== sessionId) return []
          this.menus = menus
          this.menusReady = true
          this.menuError = ''
          return menus
        }).catch(error => {
          if (this.current?.idleId !== sessionId) return []
          this.menuError = error.message || '菜单加载失败'
          throw error
        }).finally(() => { if (this.menusLoading === operation) this.menusLoading = null })
        this.menusLoading = operation
      }
      return this.menusLoading
    },
    clearLocal() {
      invalidateDictionaries()
      clearSession(this.current?.idleId)
      clearAuthorization()
      refreshers.delete(this)
      this.signedOut = true
      this.current = null
      this.menus = []
      this.menusReady = false
      this.menuError = ''
      this.menusLoading = null
    },
    async signOut({ rememberTarget = false } = {}) {
      if (this.signingOut) return
      this.signingOut = true
      const accessToken = this.current?.accessToken
      this.clearLocal()
      try {
        await Promise.all([logout(accessToken), this.redirectToLogin(rememberTarget)])
      } catch {
        ElMessage.warning('本页已退出，认证服务未确认退出，请关闭浏览器后再离开')
      } finally {
        this.signingOut = false
      }
    }
  }
})

export function startTokenRefreshMonitor() {
  const session = useSession()
  let timer
  function schedule(retryDelay) {
    clearTimeout(timer)
    const current = session.current
    if (!current?.accessToken || document.hidden) return
    const refreshAt = current.refreshAt
    timer = setTimeout(check, retryDelay ?? Math.min(2147483647, Math.max(1000, refreshAt - Date.now())))
  }
  async function check() {
    if (document.hidden) return
    try { await session.ensureAccessToken(); schedule() }
    catch { schedule(30000) }
  }
  watch(() => [session.current?.idleId, session.current?.refreshAt], () => schedule(), { immediate: true })
  document.addEventListener('visibilitychange', () => { if (!document.hidden) void check() })
  window.addEventListener('focus', () => { void check() })
}

export function startPageSessionMonitor() {
  const session = useSession()
  window.addEventListener('pageshow', event => {
    // 从浏览器前进/后退缓存恢复的页面也不复用旧账号。
    if (event.persisted && session.authenticated) location.reload()
  })
}
