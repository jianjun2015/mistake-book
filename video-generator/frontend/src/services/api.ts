import axios from 'axios'

/** 访问令牌（后端 VIDEO_API_TOKEN）：用户可在「API 配置」页填写，保存在浏览器本地 */
export const TOKEN_STORAGE_KEY = 'video_api_token'

export function getApiToken(): string {
  try { return localStorage.getItem(TOKEN_STORAGE_KEY) || '' } catch { return '' }
}

export function setApiToken(token: string) {
  try {
    if (token) localStorage.setItem(TOKEN_STORAGE_KEY, token)
    else localStorage.removeItem(TOKEN_STORAGE_KEY)
  } catch { /* ignore */ }
}

const api = axios.create({
  baseURL: '/video-api',
  timeout: 30000,
})

// 自动携带访问令牌
api.interceptors.request.use((config) => {
  const token = getApiToken()
  if (token) {
    config.headers = config.headers || {}
    ;(config.headers as any).Authorization = `Bearer ${token}`
  }
  return config
})

api.interceptors.response.use(
  r => r,
  e => {
    const status = e?.response?.status
    if (status === 401 || status === 503) {
      const detail = e?.response?.data?.detail
      console.error('鉴权失败:', detail || status)
    } else {
      console.error('API Error:', e?.response?.data || e.message)
    }
    return Promise.reject(e)
  },
)

export default api

/**
 * 把后端返回的视频相对路径转换为浏览器可访问地址。
 * 后端返回 /api/videos/{id}（直连后端可用），前端经 nginx 走 /video-api 前缀。
 * 视频标签无法携带请求头，因此令牌通过 ?token= 附带（仅 /api/videos/** 支持）。
 */
export function videoSrc(url: string): string {
  if (!url) return url
  let resolved = url
  if (url.startsWith('/api/')) resolved = '/video-api' + url.slice(4)
  else if (url.startsWith('https://') || url.startsWith('http://')) return url
  // 兼容历史数据里的 /video-api 前缀
  const token = getApiToken()
  if (token && resolved.startsWith('/video-api/videos/')) {
    return `${resolved}${resolved.includes('?') ? '&' : '?'}token=${encodeURIComponent(token)}`
  }
  return resolved
}
