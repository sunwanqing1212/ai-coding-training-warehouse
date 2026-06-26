import request from '@/utils/request'

/**
 * 下载需求信息导入模板
 */
export function downloadTemplate() {
  return request({
    url: '/requirement/template',
    method: 'get',
    responseType: 'blob'
  })
}
