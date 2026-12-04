import axios from 'axios'
import { ElMessage } from 'element-plus'
import { getToken, clearAuth } from '@/utils/auth'

const request = axios.create({
  baseURL: '/api',
  timeout: 20000
})

request.interceptors.request.use((config) => {
  const token = getToken()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

/**
 * 登录页本身不应该被 401 处理逻辑强制刷新，
 * 否则密码输错时错误提示会随着整页刷新一闪而过。
 */
function isOnLoginPage() {
  return window.location.pathname.startsWith('/login')
}

request.interceptors.response.use(
  (response) => {
    const body = response.data
    if (body && typeof body.code === 'number') {
      if (body.code === 0) {
        return body.data
      }
      ElMessage.error(body.message || '请求失败')
      if (body.code === 401 && !isOnLoginPage()) {
        clearAuth()
        window.location.href = '/login'
      }
      return Promise.reject(new Error(body.message || '请求失败'))
    }
    return body
  },
  (error) => {
    const status = error.response?.status
    if (status === 401) {
      if (isOnLoginPage()) {
        ElMessage.error(error.response?.data?.message || '用户名或密码错误')
      } else {
        ElMessage.error('登录已过期，请重新登录')
        clearAuth()
        window.location.href = '/login'
      }
    } else if (status === 403) {
      ElMessage.error('当前角色无权访问')
    } else {
      ElMessage.error(error.response?.data?.message || '网络异常，请稍后重试')
    }
    return Promise.reject(error)
  }
)

export default request
