<template>
  <div class="page-container">
    <el-card class="page-card">
      <div slot="header" class="page-card__header">
        <span class="page-card__title">需求信息导入</span>
        <div class="page-card__actions">
          <el-button
            type="primary"
            size="small"
            icon="el-icon-download"
            :loading="downloadLoading"
            @click="handleDownloadTemplate">
            下载模板
          </el-button>
          <el-upload
            class="upload-btn"
            action="/api/requirement/import"
            accept=".xlsx,.xls"
            :show-file-list="false"
            :before-upload="beforeUpload"
            :on-success="handleImportSuccess"
            :on-error="handleImportError">
            <el-button type="primary" size="small" icon="el-icon-upload2">批量导入</el-button>
          </el-upload>
        </div>
      </div>

      <div v-if="importResult" class="result-section">
        <el-alert
          :title="importResult.success ? '导入成功' : '导入失败'"
          :type="importResult.success ? 'success' : 'error'"
          :description="resultDescription"
          :closable="false"
          show-icon />

        <el-table
          v-if="importResult.failures && importResult.failures.length > 0"
          :data="importResult.failures"
          border
          size="small"
          style="margin-top: 15px">
          <el-table-column prop="rowIndex" label="行号" width="100" />
          <el-table-column prop="field" label="字段" width="200" />
          <el-table-column prop="reason" label="错误原因" />
        </el-table>
      </div>

      <el-card shadow="never" class="tips-card">
        <div class="tips-title">导入说明</div>
        <ul class="tips-list">
          <li>仅支持 .xlsx 和 .xls 格式的 Excel 文件</li>
          <li>请使用「下载模板」获取标准导入模板</li>
          <li>单次导入最多 1000 条数据</li>
          <li>需求名称、产品经理、归属系统、初核工作量、初核金额为必填项</li>
          <li>初核工作量和初核金额必须大于 0，最多保留 2 位小数</li>
          <li>任何一行数据校验失败，整批数据都不会导入</li>
        </ul>
      </el-card>
    </el-card>
  </div>
</template>

<script>
import { downloadTemplate } from '@/api/requirement'

export default {
  name: 'Requirement',
  data() {
    return {
      downloadLoading: false,
      importResult: null
    }
  },
  computed: {
    resultDescription() {
      if (!this.importResult) return ''
      const { totalRows, successCount, failCount, errorCount } = this.importResult
      return `共 ${totalRows} 条，成功 ${successCount} 条，失败 ${failCount} 条（含 ${errorCount || 0} 处错误）`
    }
  },
  methods: {
    handleDownloadTemplate() {
      this.downloadLoading = true
      downloadTemplate().then(blob => {
        const link = document.createElement('a')
        link.href = URL.createObjectURL(blob)
        link.download = 'requirement_import_template.xlsx'
        document.body.appendChild(link)
        link.click()
        document.body.removeChild(link)
        URL.revokeObjectURL(link.href)
        this.$message.success('模板下载成功')
      }).catch(err => {
        this.$message.error(err.message || '模板下载失败')
      }).finally(() => {
        this.downloadLoading = false
      })
    },
    beforeUpload(file) {
      const isExcel = file.name.endsWith('.xlsx') || file.name.endsWith('.xls')
      if (!isExcel) {
        this.$message.error('仅支持 .xlsx 和 .xls 文件')
        return false
      }
      return true
    },
    handleImportSuccess(res) {
      if (res.code === 200) {
        this.importResult = res.data
        if (this.importResult.success) {
          this.$message.success(res.message || '导入成功')
        } else {
          this.$message.warning(res.message || '导入失败，请修正后重新上传')
        }
      }
      // 非 200 由 request 拦截器统一提示，不再重复弹窗
    },
    handleImportError(error) {
      const status = error && error.status ? error.status : ''
      const message = (error && error.message) || error || '导入请求失败'
      this.$message.error(`导入失败：HTTP ${status} ${message}`)
    }
  }
}
</script>

<style scoped>
.upload-btn {
  display: inline-block;
  margin-left: 8px;
}
.result-section {
  margin-top: 15px;
}
.tips-card {
  margin-top: 15px;
  background-color: #f5f7fa;
}
.tips-title {
  font-weight: 600;
  margin-bottom: 10px;
  color: #303133;
}
.tips-list {
  padding-left: 20px;
  color: #606266;
  line-height: 1.8;
}
.tips-list li {
  margin-bottom: 5px;
}
</style>
