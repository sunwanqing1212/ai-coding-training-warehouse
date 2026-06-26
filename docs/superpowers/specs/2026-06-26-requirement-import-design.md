# 需求信息批量导入功能设计文档

## 1. 背景与目标

### 1.1 背景
目前科室软件的日常需求开发工作由合作伙伴供应商负责。需求正式开发前产品经理需初步预估工作量，开发结束后还需对实际工作量进行最终核定。当前流程依赖在线表格管理，存在流程分散、效率低、统计不便、状态不透明、历史追溯困难等问题。

### 1.2 目标
建设工作量核定管理系统，实现需求工作量的线上化管理。本次聚焦第一个可独立完成的需求——**需求信息批量导入功能**，通过 Excel 模板批量录入需求信息，减少人工干预，为后续填写、核定、催办等功能提供数据基础。

## 2. 范围

### 2.1 包含内容
- 新增「需求信息」模块
- 提供标准 Excel 导入模板下载
- 支持 Excel 批量导入需求信息
- 导入时进行数据校验，失败时返回具体行号和错误原因
- 导入成功后生成「待填写」状态的需求记录
- 新增前端页面 `/requirement` 用于模板下载和导入

### 2.2 不包含内容
- 需求信息的手动新增、编辑、删除
- 角色权限控制（产品经理/开发管理员/系统管理员）
- 最终核定工作量填写
- 催办通知功能
- 复杂的站内信/消息推送机制

> 说明：PDF 验收标准中提到的「导入成功后自动向对应产品经理发送待填写通知」，本次通过将需求状态置为「待填写」来实现。后续产品经理登录后可直接查询本人负责的待填写需求，催办和通知机制在后续需求中扩展。

## 3. 数据模型

### 3.1 新增表 `t_requirement`

| 字段 | 类型 | 约束 | 说明 |
|---|---|---|---|
| `id` | BIGINT | PK, AUTO_INCREMENT | 主键 |
| `requirement_name` | VARCHAR(200) | NOT NULL | 需求名称 |
| `requirement_desc` | TEXT | NULL | 需求描述 |
| `product_manager` | VARCHAR(100) | NOT NULL | 产品经理 |
| `belong_system` | VARCHAR(100) | NOT NULL | 归属系统 |
| `initial_workload` | DECIMAL(10,2) | NOT NULL | 初核工作量（人天） |
| `initial_amount` | DECIMAL(12,2) | NOT NULL | 初核金额（元） |
| `final_workload` | DECIMAL(10,2) | NULL | 最终核定工作量（人天） |
| `reduced_workload` | DECIMAL(10,2) | NULL | 核减工作量（人天） |
| `status` | TINYINT | NOT NULL DEFAULT 0 | 0=待填写，1=已填写，2=已核定 |
| `import_batch_no` | VARCHAR(64) | NULL | 导入批次号（UUID） |
| `create_by` | VARCHAR(100) | NULL | 导入人 |
| `remark` | VARCHAR(500) | NULL | 备注 |
| `create_time` | DATETIME | NOT NULL | 创建时间 |
| `update_time` | DATETIME | NOT NULL | 更新时间 |

### 3.2 索引建议
- 主键索引：`id`
- 业务唯一索引：`(requirement_name, product_manager, belong_system)`，防止重复导入产生重复记录
- 业务查询索引：`status`, `product_manager`, `belong_system`（后续功能使用）
- 批次索引：`import_batch_no`

## 4. Excel 模板

### 4.1 模板字段

| 列名 | 列顺序 | 必填 | 数据类型 | 长度/范围限制 |
|---|---|---|---|---|
| 需求名称 | A | 是 | 字符串 | ≤ 200 字 |
| 需求描述 | B | 否 | 字符串 | 无明确限制 |
| 产品经理 | C | 是 | 字符串 | ≤ 100 字 |
| 归属系统 | D | 是 | 字符串 | ≤ 100 字 |
| 初核工作量（人天） | E | 是 | 数字 | > 0，最多 2 位小数 |
| 初核金额（元） | F | 是 | 数字 | > 0，最多 2 位小数 |
| 备注 | G | 否 | 字符串 | ≤ 500 字 |

### 4.2 模板下载
- 接口：`GET /api/requirement/template`
- 响应：返回 `.xlsx` 文件流
- 文件名：`requirement_import_template.xlsx`
- 模板中第一行为表头，第二行为示例数据，后续行为实际导入数据
- 解析时按列顺序映射，表头名称仅作展示；请使用标准模板，不要随意调整列顺序

## 5. 后端设计

### 5.1 文件结构

沿用项目现有分层：

```
yxtyg-admin/src/main/java/com/jscm/yxtyg/
├── controller/RequirementController.java
├── service/RequirementService.java
├── service/impl/RequirementServiceImpl.java
├── mapper/RequirementMapper.java
├── entity/Requirement.java
├── dto/RequirementImportDTO.java      # EasyExcel 行映射对象
└── vo/RequirementImportResultVO.java

yxtyg-admin/src/main/resources/
├── mapper/RequirementMapper.xml
├── template/requirement_import_template.xlsx
└── db/init.sql（追加 t_requirement 建表语句）
```

### 5.2 接口定义

#### 5.2.1 下载导入模板

```http
GET /api/requirement/template
```

响应头：
```
Content-Type: application/vnd.openxmlformats-officedocument.spreadsheetml.sheet
Content-Disposition: attachment; filename="requirement_import_template.xlsx"
```

#### 5.2.2 批量导入

```http
POST /api/requirement/import
Content-Type: multipart/form-data

file: <Excel 文件>
```

成功响应示例：
```json
{
  "code": 200,
  "message": "导入成功",
  "data": {
    "success": true,
    "totalRows": 10,
    "successCount": 10,
    "failCount": 0,
    "failures": []
  }
}
```

失败响应示例（校验不通过）：
```json
{
  "code": 200,
  "message": "导入失败，请修正后重新上传",
  "data": {
    "success": false,
    "totalRows": 10,
    "successCount": 0,
    "failCount": 2,
    "failures": [
      { "rowIndex": 3, "field": "初核工作量（人天）", "reason": "必须是大于0的数字" },
      { "rowIndex": 7, "field": "需求名称", "reason": "不能为空" }
    ]
  }
}
```

### 5.3 导入流程

1. Controller 接收 `MultipartFile` 参数
2. Service 生成导入批次号 `importBatchNo = UUID`
3. 校验文件类型，仅允许 `.xlsx` 和 `.xls`
4. 使用 EasyExcel 读取 Excel，从第 2 行开始逐行映射为 `RequirementImportDTO`
5. 逐行执行数据校验，收集所有错误（行号 + 字段 + 原因）
6. 若存在任何校验错误：
   - 不写入数据库
   - 返回失败明细
7. 若全部校验通过：
   - 将 `RequirementImportDTO` 转换为 `Requirement` Entity
   - 设置 `status = 0`、`importBatchNo`、`create_time`、`update_time`
   - 使用 MyBatis-Plus `saveBatch` 批量插入
   - 返回导入成功结果

### 5.4 校验规则

1. **文件校验**
   - 文件不能为空
   - 文件后缀必须是 `.xlsx` 或 `.xls`
   - Sheet 中至少包含 1 行数据（除表头外）

2. **字段校验**
   - 需求名称：必填，长度 ≤ 200
   - 产品经理：必填，长度 ≤ 100
   - 归属系统：必填，长度 ≤ 100
   - 初核工作量（人天）：必填，必须是数字，> 0，最多 2 位小数，且不超过 99999999.99（对应字段存储精度）
   - 初核金额（元）：必填，必须是数字，> 0，最多 2 位小数，且不超过 9999999999.99（对应字段存储精度）
   - 备注：可选，长度 ≤ 500

3. **整批校验原则**
   - 全部行校验通过后才写入数据库
   - 任一失败则整批回滚，返回所有错误明细
   - 行号以 Excel 实际行号为准（表头为第 1 行，数据从第 2 行开始）

### 5.5 错误处理

| 错误场景 | 处理方式 |
|---|---|
| 文件类型错误 | 直接返回 `Result.error("仅支持 .xlsx 和 .xls 文件")` |
| 空文件或空 Sheet | 返回「未读取到有效数据」 |
| 单行校验失败 | 收集错误，继续校验剩余行，最终统一返回 |
| 全部校验通过但数据库写入失败 | 事务回滚，返回「导入失败，请稍后重试」 |
| 未知异常 | Controller 统一捕获，返回 `Result.error` |

## 6. 前端设计

### 6.1 路由

在 `yxtyg-web/src/router/index.js` 新增：

```js
{
  path: '/requirement',
  name: 'Requirement',
  component: () => import('../views/Requirement.vue'),
  meta: { title: '需求信息管理' }
}
```

### 6.2 页面文件

- `yxtyg-web/src/views/Requirement.vue`
- `yxtyg-web/src/api/requirement.js`

### 6.3 页面布局

遵循 `AGENTS.md` 和 `docs/frontend-layout-guidelines.md`：

- 根容器：`.page-container`
- 一级内容块：`.page-card`
- 卡片头部：`.page-card__header` / `.page-card__title` / `.page-card__actions`

### 6.4 页面元素

1. **操作按钮区**
   - 「下载模板」按钮：调用 `/api/requirement/template`
   - 「批量导入」按钮：使用 `el-upload` 组件，action 为 `/api/requirement/import`

2. **导入结果区**
   - 导入成功后显示：`共 X 条，成功 X 条，失败 X 条`
   - 导入失败时显示错误明细表格：行号、字段、错误原因

3. **导入说明区**
   - 说明支持的文件格式
   - 说明必填字段和常见错误

### 6.5 API 封装

```js
// yxtyg-web/src/api/requirement.js
import request from '@/utils/request'

export function downloadTemplate() {
  return request.get('/requirement/template', {
    responseType: 'blob'
  })
}
```

导入接口由 `el-upload` 直接调用，不额外封装。

## 7. 非功能性要求

- **事务一致性**：导入写入必须在一个事务中，失败时全部回滚；解析与校验在事务外执行，仅批量保存处于事务内
- **性能**：本次按单次导入 ≤ 1000 条设计，使用 MyBatis-Plus `saveBatch` 默认批次大小；超过上限时直接返回错误，不进入保存流程
- **安全性**：前端限制文件类型，后端再次校验文件类型，防止绕过；上传接口需接入认证后方可投入生产，当前版本为内部功能验证，未做权限控制
- **可维护性**：校验逻辑集中管理，便于后续扩展字段和规则
- **兼容性**：保持 Vue 2 + Element UI + Spring Boot 2.7 现有技术栈

## 8. 测试策略

### 8.1 后端单元测试

- 校验工具类测试：必填、长度、数字范围、小数位
- EasyExcel 监听器测试：空行、跳行、字段映射

### 8.2 后端集成测试

- 上传有效 Excel，验证数据库写入条数与 Excel 行数一致
- 上传含错误数据的 Excel，验证返回失败明细且数据库无新增
- 上传非 Excel 文件，验证返回错误
- 上传空 Sheet，验证返回「未读取到有效数据」

### 8.3 前端手动验证

- 模板下载文件名正确
- 成功导入后显示成功提示
- 失败导入后显示失败明细表格
- 文件类型限制生效

## 9. 数据库初始化

需在 `yxtyg-admin/src/main/resources/db/init.sql` 中追加 `t_requirement` 建表语句，并在 `docs` 目录下保留同步的 SQL 脚本。

## 10. 后续扩展

本次设计为后续功能预留了扩展点：

- `status` 字段支持后续「已填写」「已核定」状态流转
- `final_workload` 和 `reduced_workload` 字段支持最终核定和核减计算
- `product_manager` 字段支持后续按产品经理筛选和权限控制
- `import_batch_no` 字段支持按批次追溯导入记录

## 11. 验收标准

- [ ] 可下载标准 Excel 模板
- [ ] 可批量导入有效数据，导入后数据库生成状态为「待填写」的记录
- [ ] 数据格式错误时提示具体行号和错误原因
- [ ] 整批数据校验失败时不写入数据库
- [ ] 导入成功的记录可在后续功能中按产品经理和状态查询
