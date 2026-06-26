# 需求信息批量导入功能对抗性评审修复报告

- **分支：** `fix/requirement-import-adversarial-review`
- **提交：** `e42a25e8e9a4a8fcfa5b517093e28ece0aa8b1ff`（代码修复提交；报告本身在后续提交中补充）
- **状态：** DONE

---

## 修复清单

### Critical

| 编号 | 问题 | 修复方式 |
|---|---|---|
| CR-1 | 未限制文件大小与单次导入行数 | 在 `application.yml` 增加 `requirement.import.max-rows: 1000`；`RequirementServiceImpl` 注入该配置，解析完成后校验 `successRows + failRowCount > maxRows`，超过则返回 `"单次导入不能超过 1000 条"`。空行不计入上限。 |
| CR-2 | 上传接口未做身份认证与权限控制 | 因项目无认证框架，未引入完整权限体系。在 `RequirementController` 两个接口前添加 TODO 注释，明确生产环境需接入认证与权限；在《设计文档》第 7 节“非功能性要求”中补充“上传接口需接入认证后方可投入生产；当前版本为内部功能验证，未做权限控制”。 |

### Important

| 编号 | 问题 | 修复方式 |
|---|---|---|
| IM-1 | `failCount` 语义错误 | `RequirementImportResultVO` 增加 `errorCount` 字段；`failCount` 改为按失败行去重统计，`errorCount` 为全部校验错误数；前端展示改为“共 X 条，成功 Y 条，失败 Z 条（含 W 处错误）”；测试断言同步更新。 |
| IM-2 | `create_by` 硬编码为 `system` | `RequirementService.importExcel` 增加 `createBy` 参数；`RequirementServiceImpl` 使用传入值填充 `create_by`；`RequirementController` 以 `"system"` 作为兜底值传入，并在调用处保留 TODO 注释，待接入认证后替换为真实用户。 |
| IM-3 | 未做去重/幂等控制 | 在 `init.sql` 与 `docs/requirement_table_init.sql` 中为 `t_requirement` 增加唯一索引 `uk_requirement_name_pm_system (requirement_name, product_manager, belong_system)`；`RequirementServiceImpl` 在保存前按该键检查数据库及本批次内重复，重复行返回错误 `"该需求已存在"`。 |
| IM-4 | 事务边界过大 | `importExcel` 移除 `@Transactional`；新增 `@Transactional(rollbackFor = Exception.class)` 的 `saveRequirements` 方法，并通过 `@Lazy` 自注入代理调用，确保仅批量保存处于事务中；保存异常时返回 `"保存失败，请重试"`。 |
| IM-5 | Controller 通过字符串匹配识别文件类型错误 | 新增 `InvalidFileTypeException`；`RequirementServiceImpl` 文件类型校验失败时抛出该异常；`RequirementController` 捕获后返回 `Result.error("仅支持 .xlsx 和 .xls 文件")`，不再依赖文案字符串。 |
| IM-6 | 空行判定不全面 | `isEmptyRow` 增加对 `requirementDesc` 和 `remark` 的检查，所有字段均为空时才视为空行跳过。 |
| IM-7 | 前端模板下载未处理非 Excel 错误响应 | `request.js` 对 blob 响应返回完整 `response` 对象；`requirement.js` 检查 `content-type`，非 Excel/ octet-stream 时读取 blob 文本并解析错误消息，抛出 Promise 错误；`Requirement.vue` 中使用 `err.message` 提示用户。 |
| IM-8 | 集成测试依赖外部 MySQL | `pom.xml` 增加 H2 test 依赖；新增 `src/test/resources/application-test.yml` 与 `src/test/resources/db/schema.sql`；`RequirementServiceImplTest` 增加 `@ActiveProfiles("test")` 与 `@TestPropertySource(locations = "classpath:application-test.yml")`。 |
| IM-9 | `testImportWithValidationError` 未加 `@Transactional` | 已为该测试方法添加 `@Transactional`，事务回滚保证测试环境清理。 |

### Minor

| 编号 | 问题 | 修复方式 |
|---|---|---|
| MN-1 | 数值上限校验未写入设计文档 | 在《设计文档》第 5.4 节校验规则中补充：初核工作量 ≤ 99999999.99、初核金额 ≤ 9999999999.99（对应字段存储精度）。 |
| MN-2 | 模板文件无生成脚本/说明 | 新增测试包 `RequirementTemplateGenerator`，可通过 `main` 方法重新生成模板；`RequirementController.downloadTemplate` 注释中说明模板由该类生成。 |
| MN-3 | 前端代码存在计划外修改 | 在《实现计划》前端文件清单中补充 `yxtyg-web/src/utils/request.js`。 |
| MN-4 | 导入模板没有示例数据 | 重新运行模板生成器，在模板第二行写入示例数据；`requirement_import_template.xlsx` 已更新。 |
| MN-5 | Excel 表头映射依赖中文名称 | `RequirementImportDTO` 中每个 `@ExcelProperty` 增加 `index`，按列顺序映射；《设计文档》第 4.2 节说明“解析时按列顺序映射，表头名称仅作展示”。 |
| MN-6 | `handleImportError` 缺少兜底处理 | `Requirement.vue` 的 `handleImportError` 增强为显示 HTTP 状态码与错误详情：`"导入失败：HTTP ${status} ${message}"`。 |

---

## 验证结果

| 命令 | 结果 |
|---|---|
| `cd yxtyg-admin && mvn test` | ✅ 通过，Tests run: 10, Failures: 0, Errors: 0, Skipped: 0，未依赖外部 MySQL |
| `cd yxtyg-admin && mvn clean compile -DskipTests` | ✅ BUILD SUCCESS |
| `cd yxtyg-web && npm run build` | ✅ Build complete（仅存在资产体积警告，无编译错误） |

---

## 后续工作

1. **认证与权限：** 待项目接入统一认证/鉴权框架后，替换 `RequirementController` 中的 TODO，真实获取当前登录用户并校验“需求管理”权限。
2. **撤销/历史：** 可基于 `import_batch_no` 提供导入历史查询与按批次撤销功能。
3. **模板增强：** 后续可进一步增加“填写说明” Sheet 或表头批注，提升用户体验。
4. **CI 配置：** 建议补充 GitHub Actions / GitLab CI 流水线，使 `mvn test`、`mvn clean compile -DskipTests`、`npm run build` 在每次提交时自动执行。
