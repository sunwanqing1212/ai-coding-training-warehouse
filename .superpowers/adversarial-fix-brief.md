# Adversarial Review Fix Brief

## Context

- Branch: `fix/requirement-import-adversarial-review`
- Base: `dev` (already merged feature/requirement-import)
- Review report: `docs/superpowers/reviews/2026-06-26-requirement-import-plan-adversarial-review.md`
- User request: **fix all findings**

## Goal

Address every issue raised in the adversarial review. Where a full fix is impossible due to missing project infrastructure (auth system), document the risk and add the best possible mitigation.

## Environment

Run these exports before every build/test command:

```bash
export JAVA_HOME="/c/Users/sunwq/tools/openlogic-openjdk-8u432-b06-windows-x64"
export PATH="/c/Users/sunwq/tools/openlogic-openjdk-8u432-b06-windows-x64/bin:/c/Users/sunwq/tools/apache-maven-3.9.16/bin:$PATH"
```

MySQL for integration tests: 127.0.0.1:3306/yxtyg_db, root/123456.

## Issues to Fix

### Critical

#### CR-1. 未限制文件大小与单次导入行数

- Files: `RequirementServiceImpl.java`, `application.yml`
- Requirement: design spec says "单次导入 ≤ 1000 条".
- Fix:
  - Add `requirement.import.max-rows=1000` to `application.yml`.
  - Inject `@Value("${requirement.import.max-rows:1000}")` in `RequirementServiceImpl`.
  - During EasyExcel parsing, after parsing finishes, if `successList.size() + failedRows.size() > maxRows`, return failure with reason `"单次导入不能超过 {maxRows} 条"`.
  - Do NOT count empty rows toward the limit.

#### CR-2. 上传接口未做身份认证与权限控制

- Context: project has no auth/security framework. Cannot introduce full auth without major scope expansion.
- Fix:
  - Add a prominent TODO comment in `RequirementController.java` above both endpoints:
    ```java
    // TODO: 接入认证后，此处需校验当前登录用户并传入 Service 作为 create_by；
    //       生产环境应限制只有具备「需求管理」权限的用户才能调用导入接口。
    ```
  - Update the spec document section "非功能性需求" to add:
    - "上传接口需接入认证后方可投入生产；当前版本为内部功能验证，未做权限控制。"
  - This is acceptable because the original spec already excluded role-based permissions from this feature.

### Important

#### IM-1. `failCount` 语义错误

- File: `RequirementServiceImpl.java`, `RequirementImportResultVO.java`, `Requirement.vue`
- Fix:
  - Change `RequirementImportResultVO.failCount` to mean "number of failed rows".
  - Add `errorCount` field to mean "number of validation errors".
  - In `RequirementServiceImpl`, compute `failRowCount` by collecting distinct row indexes from `allFailures`.
  - Set `result.setFailCount(failRowCount)` and `result.setErrorCount(allFailures.size())`.
  - Update frontend `Requirement.vue` to display both:
    - "共 X 条，成功 Y 条，失败 Z 条（含 W 处错误）"
  - Update tests accordingly.

#### IM-2. `create_by` 硬编码为 `system`

- File: `RequirementServiceImpl.java`, `RequirementController.java`
- Context: no authentication context.
- Fix:
  - Add `createBy` parameter to `RequirementService.importExcel(MultipartFile file, String createBy)`.
  - In `RequirementController.importExcel`, pass `"system"` as fallback, wrapped in the same TODO comment.
  - Remove TODO from service; keep TODO in controller where the auth integration will eventually happen.
  - This keeps the service testable and makes the audit field explicit.

#### IM-3. 未做去重/幂等控制

- Files: `RequirementServiceImpl.java`, `init.sql`, `requirement_table_init.sql`
- Fix:
  - Add a unique index on `(requirement_name, product_manager, belong_system)` to `t_requirement`.
  - In `RequirementServiceImpl.importExcel`, before `saveBatch`, check the existing database for duplicates by the same key.
  - If duplicates found, add failures for those rows with reason `"该需求已存在"` and do not attempt insert.
  - Note: This is a best-effort in-app check; the DB unique constraint is the final guard.
  - Update SQL scripts (init.sql and docs/requirement_table_init.sql) with the new unique index.

#### IM-4. 事务边界过大

- File: `RequirementServiceImpl.java`
- Fix:
  - Refactor: make `importExcel` non-transactional.
  - Extract a private method `saveRequirements(List<Requirement> entities)` annotated with `@Transactional(rollbackFor = Exception.class)`.
  - Call it from `importExcel` after parsing/validation.
  - If `saveRequirements` throws, `importExcel` catches and returns a failure result with reason `"保存失败，请重试"`.

#### IM-5. Controller 通过字符串匹配失败原因来识别文件类型错误

- Files: `RequirementController.java`, `RequirementServiceImpl.java`
- Fix:
  - Create a checked/unchecked exception `InvalidFileTypeException` in `yxtyg-admin/src/main/java/com/jscm/yxtyg/exception/` (reuse existing exception package).
  - In `RequirementServiceImpl.importExcel`, throw `InvalidFileTypeException` for file type errors.
  - In `RequirementController.importExcel`, catch `InvalidFileTypeException` and return `Result.error("仅支持 .xlsx 和 .xls 文件")`.
  - For other exceptions/failures, return the existing structured `Result.success("导入失败...", result)`.

#### IM-6. 空行判定不全面

- File: `RequirementServiceImpl.java`
- Fix:
  - Update `isEmptyRow` to check ALL fields: `requirementName`, `requirementDesc`, `productManager`, `belongSystem`, `initialWorkload`, `initialAmount`, `remark`.
  - If all are blank/empty, skip the row.

#### IM-7. 前端模板下载未处理服务端返回非 200/JSON 错误

- Files: `yxtyg-web/src/api/requirement.js`, `yxtyg-web/src/views/Requirement.vue`
- Fix:
  - In `downloadTemplate()`, after receiving the blob, check `response.headers['content-type']`.
  - If it is not `application/vnd.openxmlformats-officedocument.spreadsheetml.sheet` (and not `application/octet-stream`), read the blob as text, parse as JSON if possible, and show an error message.
  - In `Requirement.vue`, wrap the download call in try/catch and show `$message.error` on failure.

#### IM-8. 集成测试依赖外部 MySQL

- Files: `pom.xml`, test resources, `RequirementServiceImplTest.java`
- Fix:
  - Add H2 in-memory database dependency to `yxtyg-admin/pom.xml` with scope `test`.
  - Add `src/test/resources/application-test.yml` with H2 configuration.
  - Annotate `RequirementServiceImplTest` with `@TestPropertySource(locations = "classpath:application-test.yml")` or `@ActiveProfiles("test")`.
  - Add `schema.sql` or use H2 init with `t_requirement` DDL in test resources, OR rely on MyBatis-Plus auto DDL if available.
  - Preferred: use H2 with `MODE=MySQL` and include the `t_requirement` DDL in `src/test/resources/db/schema.sql`.
  - Run `mvn test` and confirm tests pass without external MySQL.

#### IM-9. `testImportWithValidationError` 未加 `@Transactional`

- File: `RequirementServiceImplTest.java`
- Fix:
  - Add `@Transactional` to `testImportWithValidationError`.
  - Keep the `countBefore/countAfter` assertion as a double-check, but the transaction rollback will now guarantee cleanup.

### Minor

#### MN-1. 数值上限校验未写入设计文档

- File: `docs/superpowers/specs/2026-06-26-requirement-import-design.md`
- Fix: Add a note in the validation rules section stating:
  - "初核工作量不超过 99999999.99，初核金额不超过 9999999999.99（对应字段存储精度）。"

#### MN-2. 模板文件无生成脚本/说明

- Files: `docs/requirement_table_init.sql` (no), `yxtyg-admin/src/test/java/com/jscm/yxtyg/util/RequirementTemplateGenerator.java` or similar
- Fix:
  - Create `yxtyg-admin/src/test/java/com/jscm/yxtyg/util/RequirementTemplateGenerator.java` (test scope) that generates the template file.
  - Add a short comment at the top of `RequirementController.downloadTemplate` explaining how to regenerate the template.
  - Or add a README note in `yxtyg-admin/src/main/resources/template/README.md`.
  - Simplest acceptable fix: add a Java class in test package with a `main` method to regenerate the template, and document it.

#### MN-3. 前端代码存在计划外的修改

- File: `docs/superpowers/plans/2026-06-26-requirement-import-plan.md`
- Fix: Update the "前端新增/修改文件" table to include `yxtyg-web/src/utils/request.js`.

#### MN-4. 导入模板没有示例数据或填写说明

- File: `yxtyg-admin/src/main/resources/template/requirement_import_template.xlsx`
- Fix:
  - Regenerate the template to include one row of example data after the header.
  - Or add a second sheet named "填写说明" with field explanations.
  - Easiest: include one example row.

#### MN-5. Excel 表头映射依赖中文名称

- File: `RequirementImportDTO.java`
- Fix:
  - Add `index` to each `@ExcelProperty`, e.g. `@ExcelProperty(index = 0, value = "需求名称")`.
  - This makes parsing robust against header renames as long as column order is preserved.
  - Update the spec to say "按列顺序映射，表头名称仅作展示"。

#### MN-6. `handleImportError` 缺少兜底处理

- File: `yxtyg-web/src/views/Requirement.vue`
- Fix:
  - Enhance `handleImportError(error)` to display HTTP status code and a more specific message.
  - Example: `"导入失败：HTTP ${error.status} ${error.message || error}`.

## Verification

After all fixes, run:

```bash
# Backend tests (should pass without external MySQL)
cd yxtyg-admin
mvn test

# Backend compile
cd yxtyg-admin
mvn clean compile -DskipTests

# Frontend build
cd yxtyg-web
npm run build
```

All must pass.

## Commit

Commit fixes with a clear message:

```bash
git add -A
git commit -m "fix: address adversarial review findings for requirement import"
```

## Report

Write a report to `.superpowers/adversarial-fix-report.md` listing:
- Each issue and whether it was fixed or documented as known limitation
- Verification results
- Any follow-up work
