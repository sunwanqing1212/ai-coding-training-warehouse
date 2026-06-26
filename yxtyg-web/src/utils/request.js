import axios from 'axios'
import { Message, Notification } from 'element-ui'

// 创建axios实例
const service = axios.create({
  baseURL: '/api',
  timeout: 60000,
  headers: {
    'Content-Type': 'application/json;charset=utf-8'
  }
})

// 请求拦截器
service.interceptors.request.use(
  config => {
    return config
  },
  error => {
    console.error('请求错误：', error)
    return Promise.reject(error)
  }
)

// 响应拦截器
service.interceptors.response.use(
  response => {
    const res = response.data
    // blob 响应直接返回数据，避免误报
    if (response.config.responseType === 'blob') {
      return response
    }
    if (res.code !== 200) {
      // 业务错误（非200），使用顶部通知框提示，3秒后消失
      Notification({
        title: '提示',
        message: res.message || '请求失败',
        type: 'warning',
        duration: 3000
      })
      // 返回数据，让调用方自行处理
      return res
    }
    return res
  },
  error => {
    console.error('响应错误：', error)
    // 系统错误（网络错误、服务器500等），使用消息框提示
    Message.error(error.message || '网络错误')
    return Promise.reject(error)
  }
)

export default service
