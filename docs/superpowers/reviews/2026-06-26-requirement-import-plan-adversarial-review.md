# 需求信息批量导入功能实现计划对抗性评审报告

**评审对象：**

- 设计文档：`docs/superpowers/specs/2026-06-26-requirement-import-design.md`
- 实现计划：`docs/superpowers/plans/2026-06-26-requirement-import-plan.md`
- 已合并分支：`dev`

**评审时间：** 2026-06-26

---

## 总体结论

**ACCEPT_WITH_MINOR_REVISIONS**

功能代码已按计划和设计文档基本实现，前端生产构建可正常通过（`npm run build` 成功），数据库脚本、实体、Mapper、Service、Controller、前端页面、路由、菜单均到位。但从**安全、数据质量、可维护性和可执行性**角度仍存在若干必须关注的缺口，尤其是 `failCount` 语义错误、`create_by` 审计字段临时硬编码、未限制文件/行数大小、未做去重/幂等、事务边界过大等问题。这些问题不会立即导致功能崩溃，但会在生产环境或后续迭代中引发数据混乱、运维风险和用户体验问题，建议在正式上线前补齐。

---

## 关键问题（Critical issues）

> 关键问题指会阻断计划安全执行、或可能直接造成安全漏洞/数据风险的问题。

### 1. 验证环境缺失，计划中“编译/测试必过”的预期无法复现

- 当前工作机上没有安装 Java 和 Maven（`mvn` 与 `java` 均不在 `PATH` 中）。
- 计划中几乎每个 Task 都有 `mvn clean compile -DskipTests`、`mvn test -Dtest=...`、`mvn test` 等步骤，但都无法执行。
- **影响：** 后端代码是否存在编译错误、集成测试是否真能通过、MyBatis-Plus 全局逻辑删除配置是否会影响 `t_requirement` 表，均无法通过实际运行验证，计划的“可执行性”存疑。
- **建议：** 在 AGENTS.md 或项目 README 中补充 JDK/Maven 版本要求，并提供 `mvnw` 或 CI 流水线，使计划中的验证步骤可复现。

### 2. 上传接口完全未做身份认证与权限控制

- `POST /api/requirement/import` 和 `GET /api/requirement/template` 均允许匿名访问。
- 虽然设计文档明确说明“不包含角色权限控制”，但批量导入属于写操作，直接暴露会给生产环境带来：**未授权上传、潜在 DoS、数据污染**等风险。
- **建议：** 至少在控制器层加入当前登录用户校验（可复用现有 `SecurityContext`/登录拦截器），并将 `create_by` 设置为真实操作人；如系统当前确实无认证上下文，应在文档中标记为“已知生产风险”并给出排期。

### 3. 未限制文件大小与单次导入行数

- 代码中未对 Excel 行数做限制。设计文档写明“单次导入 ≤ 1000 条”，但代码没有校验或截断。
- 仅依赖 `application.yml` 的 `spring.servlet.multipart.max-file-size=50MB` 和 Tomcat 配置；一个 50MB 的 Excel 可能包含数万行，导致：
  - 事务长时间持有数据库连接；
  - `saveBatch` 默认批次 1000 可能产生大量 SQL；
  - 失败时返回的 `failures` 列表非常庞大，序列化/网络开销高。
- **建议：** 在 `RequirementServiceImpl.importExcel` 中增加 `maxRows` 校验（可配置到 `application.yml`），超过即返回明确错误，不进入解析流程。

---

## 重要问题（Important issues）

### 4. `failCount` 统计的是“错误条数”而非“失败行数”，与前端展示和验收标准不一致

- `RequirementServiceImpl` 中：`result.setFailCount(allFailures.size())`。
- 如果一行数据有 3 个字段校验失败，`failCount=3`，而 `totalRows` 是 `successList.size() + allFailures.size()`，可能出现 `failCount > totalRows` 的荒谬情况。
- 前端提示为“共 X 条，成功 X 条，失败 X 条”，用户会理解为“失败的行数”。
- **建议：** 按行去重统计失败行数，或在 VO 中新增 `failRowCount` 与 `errorCount` 两个字段，并同步调整前端文案。

### 5. `create_by` 审计字段硬编码为 `system`，存在 TODO 未解决

- `RequirementServiceImpl` 第 119 行：
  ```java
  // TODO: 当前系统无认证上下文，临时使用 system；接入登录后替换为实际导入人
  requirement.setCreateBy("system");
  ```
- 这违反了设计文档中“导入人”字段的语义，也无法满足后续按导入人追溯的需求。
- **建议：** 在 Controller 层获取当前登录用户并传入 Service；如暂时无法实现，应在发布说明中明确所有导入记录的 `create_by` 均为 `system`，并设定整改排期。

### 6. 未做去重/幂等控制，重复导入会产生重复记录

- `t_requirement` 表没有针对“需求名称 + 产品经理 + 归属系统”或 `import_batch_no` 的唯一约束。
- 用户误操作重复上传同一文件，会生成多批完全相同的“待填写”需求，造成数据冗余和后续统计混乱。
- **建议：** 至少提供两种方案之一：
  - 在导入前按文件名+MD5/批次号做幂等校验；
  - 或在数据库层增加业务唯一键，并在导入时给出“重复数据”提示。

### 7. 事务边界过大：文件解析与校验被包含在 `@Transactional` 中

- `@Transactional(rollbackFor = Exception.class)` 加在整个 `importExcel` 方法上，而方法内部先读取/解析 Excel、逐行校验，最后才写库。
- 大文件会导致数据库连接在解析期间被长时间占用，降低连接池利用率，极端情况下可能触发连接超时。
- **建议：** 将解析+校验逻辑抽到非事务方法，仅将 `saveBatch` 调用包装在独立事务中。

### 8. Controller 通过字符串匹配失败原因来识别“文件类型错误”，实现脆弱

- `RequirementController.importExcel` 中：
  ```java
  boolean isFileTypeError = result.getFailures().stream()
          .anyMatch(failure -> "仅支持 .xlsx 和 .xls 文件".equals(failure.getReason()));
  ```
- 一旦 Service 层文案调整，Controller 的判断就会失效，导致文件类型错误不再返回 `Result.error`，而是变成 `Result.success("导入失败...")`。
- **建议：** Service 层通过抛出特定异常（如 `BusinessException`）或返回特定错误码来标识文件类型错误，Controller 不要依赖文案字符串。

### 9. 空行判定不全面，可能导致“仅有备注/描述”的数据被静默跳过

- `isEmptyRow` 只检查 `requirementName、productManager、belongSystem、initialWorkload、initialAmount` 五个字段。
- 如果用户只填写了“需求描述”和“备注”，其余为空，该行会被当成空行跳过且没有任何提示。
- **建议：** 空行判定应包含所有非空字段（包括 `requirementDesc`、`remark`），或在校验失败时明确提示“第 X 行缺少必填字段”。

### 10. 前端模板下载未处理服务端返回非 200/JSON 错误的情况

- `downloadTemplate()` 使用 `responseType: 'blob'`，`request.js` 对 blob 直接返回原始响应。
- 如果服务端返回 500 或业务错误 JSON，前端会把错误内容当成 Excel 文件下载，用户得到的是一个损坏的 `.xlsx`。
- **建议：** 在下载响应中检查 `Content-Type`，非 Excel 类型时提示下载失败。

### 11. 集成测试依赖外部 MySQL，无法在无数据库环境中运行

- `RequirementServiceImplTest` 是 `@SpringBootTest`，且直接使用 `application.yml` 中配置的 `jdbc:mysql://127.0.0.1:3306/yxtyg_db`。
- 没有 H2/Testcontainers/独立测试配置，CI/CD 或新开发者本地若无 MySQL 则测试无法通过。
- **建议：** 为测试引入 H2 内存数据库或 Testcontainers MySQL，保证测试可独立运行。

### 12. `testImportWithValidationError` 未加 `@Transactional`，依赖前置条件判断

- 该测试通过 `countBefore / countAfter` 验证“未写入数据”，本身没有 `@Transactional` 回滚。
- 如果此前其他测试已提交脏数据，或数据库已有历史数据，`countBefore != 0` 时断言仍然成立，但无法保证“本测试未写数据”。
- **建议：** 为该测试也添加 `@Transactional`，或在每个测试前清理 `t_requirement`。

---

## 次要问题（Minor issues）

### 13. 设计文档/计划与实现存在不一致的增强项

- `RequirementImportValidator` 在校验中额外增加了数值上限校验（`99999999.99` / `9999999999.99`），这虽对应 `DECIMAL(10,2)/DECIMAL(12,2)` 的存储上限，但设计文档和计划中均未提及。
- **建议：** 同步更新设计文档或在代码注释中说明，避免用户/测试对“数值超出允许范围”感到困惑。

### 14. 下载模板实现与计划有细节差异

- 实现中使用 `java.nio.charset.StandardCharsets.UTF_8.name()` 替代了计划中的 `"UTF-8"` 字符串，这是正面改进。
- 计划中的临时 `TemplateGenerator` 类未出现在代码库中，实际模板文件是直接提交的二进制文件，无生成脚本可追溯。
- **建议：** 在 `docs` 或 `yxtyg-admin` 中保留模板生成脚本/说明，避免后续修改模板时无法复现。

### 15. 前端代码存在计划外的修改

- `yxtyg-web/src/utils/request.js` 在“修复评审意见”提交中被修改（增加 blob 响应直接返回逻辑），但计划的“前端新增/修改文件”清单中未列出该文件。
- **建议：** 计划文件清单应更新以反映实际改动，避免后续维护者遗漏。

### 16. 导入模板没有示例数据或填写说明

- 设计文档 4.1 提到“模板中第一行为表头，可附带示例数据或填写说明”。
- 实际模板文件大小仅 3743 字节，大概率只有表头，无示例数据或说明。
- **建议：** 在模板第二行增加示例数据，或在表头批注中给出填写说明。

### 17. Excel 表头映射依赖中文名称，对模板变更敏感

- `RequirementImportDTO` 使用 `@ExcelProperty("需求名称")` 等按名称映射。
- 如果用户微调列名（如多一个空格、换成英文缩写），EasyExcel 将无法映射，且不会给出清晰错误。
- **建议：** 对关键列使用 `index` 映射，或在校验失败时提示“请使用标准模板”。

### 18. `handleImportSuccess` 对非 200 响应不再弹窗，但缺少兜底处理

- 当前实现把非 200 响应交给 `request.js` 拦截器统一提示，这是好的。
- 但如果 `el-upload` 因跨域/代理问题直接触发 `on-error`，`handleImportError` 只会提示“导入请求失败”，信息过于笼统。
- **建议：** 在 `handleImportError` 中输出 HTTP 状态码或错误详情，便于排查。

---

## 计划 vs 实现差异

| 计划/设计文档 | 实际实现 | 影响 |
|---|---|---|
| 数值校验仅要求 `>0`、最多 2 位小数 | 增加了 `99999999.99` / `9999999999.99` 上限校验 | 正面增强，但与文档不一致，需同步说明 |
| 文件类型错误应直接返回 `Result.error` | Service 返回普通失败结果，Controller 通过文案字符串匹配后转 `Result.error` | 功能一致，但实现脆弱 |
| `create_by` 为“导入人” | 硬编码为 `system`，带 TODO | 审计字段失效，需整改 |
| 集成测试类整体加 `@Transactional` | 类级 `@Transactional` 被移除，仅在部分测试方法上加 | `testImportWithValidationError` 无回滚保护，存在脏数据风险 |
| 计划未列 `yxtyg-web/src/utils/request.js` | 实际修改了该文件以支持 blob | 文件清单遗漏 |
| 单次导入 ≤ 1000 条（性能要求） | 代码未做任何行数限制 | 大文件可能导致性能和稳定性问题 |
| 模板“可附带示例数据或填写说明” | 实际模板大概率只有表头 | 用户上手成本略高 |

---

## 建议（Recommendations）

1. **立即修复（建议在本次 review 后、合入 main 前完成）：**
   - 修正 `failCount` 为“失败行数”，或新增 `errorCount` 字段区分。
   - 解决 `create_by` TODO，接入当前用户上下文；如无法接入，应在发布说明中明确风险。
   - 增加单次导入最大行数限制（建议默认 1000，可配置）。
   - 将文件解析/校验移出事务，仅对 `saveBatch` 加事务。

2. **短期补齐（建议下个迭代完成）：**
   - 增加导入去重/幂等机制（文件 MD5 或业务唯一键）。
   - 用 `BusinessException`/错误码替代 Controller 中的文案字符串匹配。
   - 完善空行判定，避免静默跳过“仅有描述/备注”的行。
   - 为测试提供 H2 或 Testcontainers 配置，使其不依赖外部 MySQL。

3. **中期规划：**
   - 为 `/api/requirement/*` 增加认证与最小权限控制。
   - 提供导入历史/按批次撤销功能，利用 `import_batch_no` 字段。
   - 补充模板生成脚本和示例数据。

---

## 信心声明（Confidence statement）

**该计划在功能层面可以执行，但不建议直接按现状投入生产。**

- 功能主流程（模板下载 → Excel 解析 → 校验 → 批量写入 → 结果反馈）在代码上是自洽的，前端构建也已验证通过。
- 然而，由于当前环境缺少 Java/Maven，后端编译与测试未能实际执行，无法 100% 确认 MyBatis-Plus 全局逻辑删除、事务回滚、`saveBatch` 行为是否符合预期。
- 真正阻碍安全上线的是：`create_by` 审计字段缺失、未授权上传、无去重/行数限制、事务边界过大。这些问题不会立即让系统崩溃，但会在生产环境中造成数据质量、安全和运维隐患。

**必须变更项清单：**

1. 接入导入人上下文或移除 `create_by` 字段的审计语义；
2. 增加单次导入行数上限与文件大小提示；
3. 增加去重或幂等控制；
4. 缩小事务边界；
5. 明确上传接口的认证/权限策略（即使当前 spec 排除，也需给出生产风险说明）。

完成上述变更后，本功能可认为达到生产就绪标准。
