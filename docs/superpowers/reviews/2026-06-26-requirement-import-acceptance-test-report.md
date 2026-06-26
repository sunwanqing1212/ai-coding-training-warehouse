# 需求信息批量导入功能浏览器验收测试报告

**测试时间：** 2026-06-26  
**测试环境：**
- 后端：Spring Boot 2.7.18，端口 10010，MySQL 8
- 前端：Vue 2 + Element UI，端口 10011
- 浏览器：Chrome（由 chrome-devtools-mcp 驱动）

---

## 测试用例与结果

### 1. 页面访问

**操作：** 导航至 `http://127.0.0.1:10011/#/requirement`

**结果：** ✅ 通过

页面正确加载，显示：
- 标题：需求信息导入
- 下载模板按钮
- 批量导入按钮
- 导入说明列表（含「单次导入最多 1000 条数据」等规则）

---

### 2. 模板下载

**操作：** 点击「下载模板」按钮

**结果：** ✅ 通过

网络请求：
- `GET http://127.0.0.1:10011/api/requirement/template` → HTTP 200
- `Content-Type: application/vnd.openxmlformats-officedocument.spreadsheetml.sheet`
- `Content-Disposition: attachment; filename=requirement_import_template.xlsx`
- 响应体以 `PK` 开头，确认是合法 Excel 文件

---

### 3. 有效 Excel 导入

**操作：** 上传 `valid_requirement.xlsx`

**文件内容：**
- 需求名称：验收测试需求{时间戳}
- 产品经理：验收经理
- 归属系统：验收系统
- 初核工作量：8.5
- 初核金额：50000
- 备注：验收备注

**结果：** ✅ 通过

页面提示：
```
导入成功
共 1 条，成功 1 条，失败 0 条（含 0 处错误）
```

数据库验证：
```sql
SELECT requirement_name, product_manager, belong_system, initial_workload, initial_amount, status, create_by
FROM t_requirement WHERE requirement_name LIKE '验收测试需求%';
```

查询到 1 条记录，`status=0`（待填写），`create_by=system`，数据与上传内容一致。

---

### 4. 无效 Excel 导入（校验失败 + 整批回滚）

**操作：** 上传 `invalid_requirement.xlsx`

**文件内容：**
- 需求名称：空
- 产品经理：测试经理
- 归属系统：测试系统
- 初核工作量：-1
- 初核金额：abc

**结果：** ✅ 通过

页面提示：
```
导入失败
共 1 条，成功 0 条，失败 1 条（含 3 处错误）
```

错误明细：
| 行号 | 字段 | 错误原因 |
|---|---|---|
| 2 | 需求名称 | 不能为空 |
| 2 | 初核工作量（人天） | 必须大于0 |
| 2 | 初核金额（元） | 必须是有效的数字 |

数据库验证：
```sql
SELECT COUNT(*) AS total FROM t_requirement WHERE product_manager='测试经理';
```

结果：`total = 0`，确认整批数据已回滚，未写入脏数据。

---

### 5. 非法文件类型上传

**操作：** 上传 `invalid.txt`

**结果：** ✅ 通过

页面弹出通知：
```
仅支持 .xlsx 和 .xls 文件
```

---

## 修复项验证

| 修复项 | 验收结果 |
|---|---|
| 单次导入行数限制（1000 条） | ✅ 页面说明已展示 |
| `failCount` 按失败行统计、`errorCount` 按错误数统计 | ✅ 无效导入提示「失败 1 条（含 3 处错误）」 |
| 整批回滚 | ✅ 无效数据未写入数据库 |
| 文件类型错误返回 `Result.error` | ✅ 前端弹出「仅支持 .xlsx 和 .xls 文件」 |
| 模板下载错误处理 | ✅ 下载响应 Content-Type 正确，未触发错误分支 |

---

## 总体结论

**验收通过。**

需求信息批量导入功能在浏览器端到端场景中表现符合预期：
- 模板可正常下载
- 有效数据可成功导入并落库
- 校验失败时整批回滚，不污染数据库
- 非法文件类型被正确拦截
- 新的 `failCount`/`errorCount` 语义在前端正确展示

剩余已知限制：认证/权限待项目接入统一登录后补齐（已在代码和文档中标注 TODO）。
