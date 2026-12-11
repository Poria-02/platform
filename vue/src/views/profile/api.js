import { http } from '@/core/http'
import { encryptForAuth } from '@/views/login/crypto'

export const fetchProfile = () => http.get('/upms/user/me', { silent: true })

export async function updateProfile({ phone, password, newpassword1 }) {
  const data = {}
  if (phone) data.phone = phone.trim()
  if (password && newpassword1) {
    const encrypted = await Promise.all([encryptForAuth(password), encryptForAuth(newpassword1)])
    data.password = encrypted[0]
    data.newpassword1 = encrypted[1]
  }
  return http.put('/upms/user/edit', data)
}
