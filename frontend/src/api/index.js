/**
 * 统一接口封装。
 * 后端统一返回 code、message、data 三段结构（第六章（二）接口设计原则）。
 */
const BASE = import.meta.env.VITE_API_BASE || '/api'

function token() {
  return localStorage.getItem('ai_exam_token') || ''
}

async function request(method, path, body, options = {}) {
  const headers = { ...(options.headers || {}) }
  const t = token()
  if (t) headers['Authorization'] = `Bearer ${t}`
  let payload
  if (body instanceof FormData) {
    payload = body
  } else if (body !== undefined) {
    headers['Content-Type'] = 'application/json'
    payload = JSON.stringify(body)
  }

  let res
  try {
    res = await fetch(BASE + path, { method, headers, body: payload,
      signal: AbortSignal.timeout(path.endsWith('/answers') || path.endsWith('/heartbeat') ? 10000 : 90000) })
  } catch (e) {
    throw new Error(e.name === 'TimeoutError' ? '请求超时，请重试' : '网络连接失败，请检查网络后重试')
  }
  let json
  try {
    json = await res.json()
  } catch (e) {
    throw new Error(`服务响应异常（HTTP ${res.status}）`)
  }
  if (json.code !== 0) {
    if (json.code === 401 && t && t === token() && path !== '/auth/login') {
      localStorage.removeItem('ai_exam_token')
      localStorage.removeItem('ai_exam_user')
      if (!location.pathname.startsWith('/login')) location.href = '/login'
    }
    const err = new Error(json.message || '请求失败')
    err.code = json.code
    throw err
  }
  return json.data
}

export const api = {
  get: (p, params) => {
    if (params) {
      const usp = new URLSearchParams()
      Object.entries(params).forEach(([k, v]) => {
        if (v !== undefined && v !== null && v !== '') usp.append(k, v)
      })
      const qs = usp.toString()
      if (qs) p += (p.includes('?') ? '&' : '?') + qs
    }
    return request('GET', p)
  },
  post: (p, body) => request('POST', p, body),
  put: (p, body) => request('PUT', p, body),
  del: (p) => request('DELETE', p)
}

/** 下载二进制文件（导入模板、成绩导出）。 */
export async function download(path, filename) {
  const res = await fetch(BASE + path, {
    headers: { Authorization: `Bearer ${token()}` }
  })
  if (!res.ok) throw new Error('下载失败')
  const blob = await res.blob()
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  document.body.appendChild(a)
  a.click()
  a.remove()
  URL.revokeObjectURL(url)
}

export default api
