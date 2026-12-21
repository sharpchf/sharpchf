import axios from 'axios'

const http = axios.create()

http.interceptors.request.use((config) => {
  const token = localStorage.getItem('token')
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

http.interceptors.response.use(
  (response) => {
    const body = response.data
    if (body.code === 20001) {
      localStorage.removeItem('token')
      if (!location.hash.startsWith('#/login')) location.hash = '#/login'
    }
    if (body.code !== 0) {
      const error = new Error(body.message || '操作失败')
      error.code = body.code
      throw error
    }
    return body.data
  },
  (error) => {
    throw new Error(error.message || '网络异常')
  }
)

export default http
