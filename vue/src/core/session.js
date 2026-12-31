import { defineStore } from 'pinia'
import { toRaw, watch } from 'vue'
import { logout } from '@/views/login/api'
import { renewAccessToken } from '@/views/oauth/callback/api'
import { clearAuthorization } from './oauth'
import { fetchMenus } from './menu'
import {
  activityKey, clearSession, confirmLogout, isLogoutPending, lastActivity, markLogoutPending,
  pendingLogoutId, pendingLogoutPrefix, readSession, saveSession, takeReloadSession, tokenDetails
} from './token'
import { createTokenRefresher } from './refresh'
import { invalidateDictionaries } from './dictionaries'

const refreshers = new WeakMap()

export const useSession = defineStore('session', {
  state: () => ({
    current: readSession(),
    signingOut: false,
    pendingLogout: pendingLogoutId(),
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
      if (isLogoutPending(current.idleId)) throw new Error('认证服务尚未确认退出，请重试退出')
      invalidateDictionaries()
      refreshers.delete(toRaw(this))
      this.signedOut = false
      this.current = { ...current, lastActivityAt: lastActivity(current) || Date.now() }
      saveSession(this.current)
      this.menus = []
      this.menusReady = false
      this.menuError = ''
      this.menusLoading = null
    },
    async restoreAfterReload() {
      if (this.pendingLogout) return false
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
      // Pinia 开发模式下每次调用的代理可能不同，同一个 store 必须共用续期任务。
      const store = toRaw(this)
      let refresh = refreshers.get(store)
      if (!refresh) {
        refresh = createTokenRefresher({
          getSession: () => this.current,
          setSession: current => { this.current = current; saveSession(current) },
          requestRefresh: renewAccessToken,
          expireSession: id => this.expireSession(id)
        })
        refreshers.set(store, refresh)
      }
      return refresh(options)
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
      refreshers.delete(toRaw(this))
      this.signedOut = true
      this.current = null
      this.menus = []
      this.menusReady = false
      this.menuError = ''
      this.menusLoading = null
    },
    async signOut({ rememberTarget = false } = {}) {
      if (!this.current || this.signingOut) return
      const { accessToken, idleId } = this.current
      // 先通知其他标签页停止自动登录，再清除本地凭据和共享的活动时间。
      markLogoutPending(idleId)
      this.pendingLogout = idleId
      this.clearLocal()
      await Promise.all([this.retryLogout(accessToken), this.redirectToLogin(rememberTarget)])
    },
    async retryLogout(accessToken) {
      const id = this.pendingLogout
      if (!id || this.current || this.signingOut) return
      this.signingOut = true
      const send = async () => {
        if (!isLogoutPending(id)) return
        await logout(accessToken, id)
        confirmLogout(id)
      }
      try {
        // 同一会话在多个标签页同时重试时只发送一次。旧浏览器使用服务端幂等校验。
        if (navigator.locks) {
          await navigator.locks.request(pendingLogoutPrefix + id, { ifAvailable: true }, lock => lock && send())
        } else await send()
      } catch {
        // 保留未确认标记，由登录页持续提示，并允许用户主动重试。
      } finally {
        this.pendingLogout = pendingLogoutId()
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
  function syncLogout() {
    session.pendingLogout = pendingLogoutId()
    if (session.current && isLogoutPending(session.current.idleId)) void session.expireSession(session.current.idleId)
  }
  window.addEventListener('storage', event => {
    if (event.key?.startsWith(pendingLogoutPrefix)) syncLogout()
  })
  window.addEventListener('pageshow', event => {
    if (!event.persisted) return
    // 从前进/后退缓存恢复的业务页不复用旧账号，登录页重新读取退出结果。
    if (session.authenticated) location.reload()
    else syncLogout()
  })
}
