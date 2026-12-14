import { watch } from 'vue'
import { ElMessage } from 'element-plus/es/components/message/index.mjs'
import { reportActivity } from '@/views/login/api'
import { useSession } from './session'
import { activityKey, lastActivity, sessionIsIdle } from './token'

const activityEvents = ['pointerdown', 'pointermove', 'keydown', 'wheel', 'touchstart']

// 只记录真实用户输入。定时续期、页面聚焦、自动滚动和后台轮询都不延长空闲时限。
export function startIdleMonitor() {
  const session = useSession()
  let timer
  let lastRecorded = 0
  let nextReportAt = 0

  function schedule() {
    clearTimeout(timer)
    const current = session.current
    if (!current) return
    const remaining = current.idleTimeout - (Date.now() - lastActivity(current))
    if (remaining <= 0) {
      void session.expireSession(current.idleId)
      ElMessage.info('长时间未操作，请重新登录')
    } else timer = setTimeout(schedule, Math.min(remaining, 2147483647))
  }

  function record(event) {
    const current = session.current
    if (!current || !event.isTrusted || document.hidden) return
    const now = Date.now()
    if (sessionIsIdle(current, now)) return schedule()
    if (now - lastRecorded < 1000) return
    lastRecorded = now
    current.lastActivityAt = now
    localStorage.setItem(activityKey(current.idleId), String(now))
    schedule()

    // 一分钟内的连续输入只上报一次，较短的服务端超时使用更小的上报间隔。
    if (now < nextReportAt || now >= current.expiresAt) return
    nextReportAt = now + Math.min(60000, current.idleTimeout / 3)
    void reportActivity(current.accessToken).catch(() => {
      if (session.current?.idleId === current.idleId) nextReportAt = Math.min(nextReportAt, now + 10000)
    })
  }

  window.addEventListener('storage', event => {
    if (!session.current || event.key !== activityKey(session.current.idleId)) return
    if (event.newValue === null) void session.expireSession(session.current.idleId)
    else schedule()
  })
  document.addEventListener('visibilitychange', () => { if (!document.hidden) schedule() })
  window.addEventListener('focus', schedule)
  for (const type of activityEvents) window.addEventListener(type, record, { passive: true })

  watch(() => session.current?.idleId, id => {
    lastRecorded = nextReportAt = 0
    if (id && !localStorage.getItem(activityKey(id))) {
      localStorage.setItem(activityKey(id), String(session.current.lastActivityAt))
    }
    schedule()
  }, { immediate: true })
}
