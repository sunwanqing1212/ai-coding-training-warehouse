import request from '@/utils/request'

const EXCEL_CONTENT_TYPE = 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'

/**
 * 下载需求信息导入模板
 * @returns {Promise<Blob>} Excel 文件 Blob
 */
export function downloadTemplate() {
  return request({
    url: '/requirement/template',
    method: 'get',
    responseType: 'blob'
  }).then(response => {
    const contentType = response.headers && response.headers['content-type']
    if (contentType && !contentType.includes(EXCEL_CONTENT_TYPE) && !contentType.includes('application/octet-stream')) {
      return readErrorFromBlob(response.data).then(message => {
        return Promise.reject(new Error(message || '模板下载失败'))
      })
    }
    return response.data
  })
}

function readErrorFromBlob(blob) {
  return new Promise(resolve => {
    const reader = new FileReader()
    reader.onload = () => {
      const text = reader.result || ''
      try {
        const json = JSON.parse(text)
        resolve(json.message || json.error || '模板下载失败')
      } catch (e) {
        resolve(text || '模板下载失败')
      }
    }
    reader.onerror = () => resolve('模板下载失败')
    reader.readAsText(blob)
  })
}
