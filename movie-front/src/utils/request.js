import axios from 'axios'
import { ElMessage } from 'element-plus'

const request = axios.create({
  baseURL: 'http://localhost:8080',
  timeout: 5000
})

request.interceptors.request.use(
  (config) => {
    const token = localStorage.getItem('token')
    if (token) {
      config.headers.Authorization = token
    }
    return config
  },
  (error) => Promise.reject(error)
)

request.interceptors.response.use(
  (response) => {
    const res = response.data
    if (res?.code === 0) {
      if (!response.config?.suppressBusinessErrorMessage) {
        ElMessage.error(res.msg || '操作失败')
      }
      return Promise.reject(res.msg || '操作失败')
    }
    return res
  },
  (error) => {
    if (!error.config?.suppressNetworkErrorMessage) {
      ElMessage.error('网络异常或服务器错误')
    }
    return Promise.reject(error)
  }
)

export default request
