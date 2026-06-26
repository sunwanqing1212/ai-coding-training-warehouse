# 需求信息批量导入功能实现计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 为 yxtyg 项目新增「需求信息批量导入功能」，提供 Excel 模板下载、批量导入、数据校验、导入结果反馈，导入成功的需求状态为「待填写」。

**Architecture:** 后端使用 Spring Boot 2.7 + MyBatis-Plus + EasyExcel 3.1.1 处理 Excel 解析和校验，保持现有 `Result` 统一返回结构；前端使用 Vue 2 + Element UI 的 `el-upload` 组件上传文件，新增 `/requirement` 页面展示导入结果。所有写入操作在单一事务中完成，校验失败时整批回滚。

**Tech Stack:** Spring Boot 2.7.18, MyBatis-Plus 3.5.3.1, EasyExcel 3.1.1, MySQL 8, Vue 2.6.14, Element UI 2.15.13, Axios

## Global Constraints

- 保持当前单体 Spring Boot 架构，不引入微服务或消息队列
- 后端沿用现有分层：`controller`、`service`、`service/impl`、`mapper`、`entity`、`dto`、`vo`
- 接口返回统一复用现有 `Result<T>`
- 新接口路径按业务域归类到 `/api/requirement`
- 前端页面根容器统一使用 `.page-container`，一级内容块使用 `.page-card`
- 所有 HTTP 请求统一走 `src/utils/request.js`，接口定义统一放 `src/api/*.js`
- 新增表结构必须同步更新 `yxtyg-admin/src/main/resources/db/init.sql` 和 `docs` 目录下的 SQL 脚本
- 配置优先放 `application.yml`，避免硬编码
- 事务涉及多表写入时必须显式使用 `@Transactional(rollbackFor = Exception.class)`

---

## File Structure

### 后端新增/修改文件

| 文件 | 类型 | 职责 |
|---|---|---|
| `yxtyg-admin/src/main/java/com/jscm/yxtyg/entity/Requirement.java` | 新建 | 需求信息实体类，映射 `t_requirement` |
| `yxtyg-admin/src/main/java/com/jscm/yxtyg/mapper/RequirementMapper.java` | 新建 | MyBatis-Plus Mapper 接口 |
| `yxtyg-admin/src/main/java/com/jscm/yxtyg/dto/RequirementImportDTO.java` | 新建 | EasyExcel 行映射 DTO |
| `yxtyg-admin/src/main/java/com/jscm/yxtyg/vo/RequirementImportResultVO.java` | 新建 | 导入结果返回 VO |
| `yxtyg-admin/src/main/java/com/jscm/yxtyg/vo/RequirementImportFailureVO.java` | 新建 | 导入失败明细 VO |
| `yxtyg-admin/src/main/java/com/jscm/yxtyg/service/RequirementService.java` | 新建 | Service 接口 |
| `yxtyg-admin/src/main/java/com/jscm/yxtyg/service/impl/RequirementServiceImpl.java` | 新建 | Service 实现，包含导入核心业务逻辑 |
| `yxtyg-admin/src/main/java/com/jscm/yxtyg/controller/RequirementController.java` | 新建 | RESTful 控制器 |
| `yxtyg-admin/src/main/resources/template/requirement_import_template.xlsx` | 新建 | 导入模板文件（通过代码生成后保存） |
| `yxtyg-admin/src/main/resources/db/init.sql` | 修改 | 追加 `t_requirement` 建表语句 |
| `docs/requirement_table_init.sql` | 新建/追加 | 同步的建表脚本 |

### 前端新增/修改文件

| 文件 | 类型 | 职责 |
|---|---|---|
| `yxtyg-web/src/api/requirement.js` | 新建 | 需求信息相关 API 封装 |
| `yxtyg-web/src/views/Requirement.vue` | 新建 | 需求信息导入页面 |
| `yxtyg-web/src/router/index.js` | 修改 | 新增 `/requirement` 路由 |
| `yxtyg-web/src/App.vue` | 修改 | 在侧边栏新增「需求信息管理」菜单项 |
| `yxtyg-web/src/utils/request.js` | 修改 | 支持 blob 响应直接返回原始响应，便于模板下载错误处理 |

---

### Task 1: 数据库表结构初始化

**Files:**
- Modify: `yxtyg-admin/src/main/resources/db/init.sql`
- Create: `docs/requirement_table_init.sql`

**Interfaces:**
- Consumes: 无
- Produces: 数据库表 `t_requirement`，供后续所有任务读写

- [ ] **Step 1: 在 `init.sql` 追加建表语句**

在 `yxtyg-admin/src/main/resources/db/init.sql` 文件末尾追加：

```sql
-- 需求信息表
CREATE TABLE IF NOT EXISTS t_requirement (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    requirement_name VARCHAR(200) NOT NULL COMMENT '需求名称',
    requirement_desc TEXT COMMENT '需求描述',
    product_manager VARCHAR(100) NOT NULL COMMENT '产品经理',
    belong_system VARCHAR(100) NOT NULL COMMENT '归属系统',
    initial_workload DECIMAL(10,2) NOT NULL COMMENT '初核工作量（人天）',
    initial_amount DECIMAL(12,2) NOT NULL COMMENT '初核金额（元）',
    final_workload DECIMAL(10,2) COMMENT '最终核定工作量（人天）',
    reduced_workload DECIMAL(10,2) COMMENT '核减工作量（人天）',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '状态：0待填写 1已填写 2已核定',
    import_batch_no VARCHAR(64) COMMENT '导入批次号',
    create_by VARCHAR(100) COMMENT '导入人',
    remark VARCHAR(500) COMMENT '备注',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_status (status),
    KEY idx_product_manager (product_manager),
    KEY idx_belong_system (belong_system),
    KEY idx_import_batch_no (import_batch_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='需求信息表';
```

- [ ] **Step 2: 同步到 docs 目录**

创建 `docs/requirement_table_init.sql`，内容同上。

- [ ] **Step 3: 本地执行建表脚本验证**

Run:
```bash
cd yxtyg-admin/src/main/resources/db
docker exec -i local-mysql mysql -uroot -p123456 yxtyg_db < init.sql
```

Expected: 命令成功执行，无报错。可通过以下命令确认表已创建：

```bash
docker exec -i local-mysql mysql -uroot -p123456 yxtyg_db -e "SHOW TABLES LIKE 't_requirement';"
```

Expected output 包含 `t_requirement` 行。

- [ ] **Step 4: Commit**

```bash
git add yxtyg-admin/src/main/resources/db/init.sql docs/requirement_table_init.sql
git commit -m "feat: add t_requirement table for requirement import"
```

---

### Task 2: 后端实体 Entity 与 Mapper

**Files:**
- Create: `yxtyg-admin/src/main/java/com/jscm/yxtyg/entity/Requirement.java`
- Create: `yxtyg-admin/src/main/java/com/jscm/yxtyg/mapper/RequirementMapper.java`

**Interfaces:**
- Consumes: 无
- Produces: `Requirement` 实体类、`RequirementMapper` 接口，供 Service 使用

- [ ] **Step 1: 创建 Requirement 实体类**

创建 `yxtyg-admin/src/main/java/com/jscm/yxtyg/entity/Requirement.java`：

```java
package com.jscm.yxtyg.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 需求信息实体类
 */
@Data
@TableName("t_requirement")
public class Requirement implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 需求名称 */
    private String requirementName;

    /** 需求描述 */
    private String requirementDesc;

    /** 产品经理 */
    private String productManager;

    /** 归属系统 */
    private String belongSystem;

    /** 初核工作量（人天） */
    private BigDecimal initialWorkload;

    /** 初核金额（元） */
    private BigDecimal initialAmount;

    /** 最终核定工作量（人天） */
    private BigDecimal finalWorkload;

    /** 核减工作量（人天） */
    private BigDecimal reducedWorkload;

    /** 状态：0待填写 1已填写 2已核定 */
    private Integer status;

    /** 导入批次号 */
    private String importBatchNo;

    /** 导入人 */
    private String createBy;

    /** 备注 */
    private String remark;

    /** 创建时间 */
    private LocalDateTime createTime;

    /** 更新时间 */
    private LocalDateTime updateTime;
}
```

- [ ] **Step 2: 创建 RequirementMapper 接口**

创建 `yxtyg-admin/src/main/java/com/jscm/yxtyg/mapper/RequirementMapper.java`：

```java
package com.jscm.yxtyg.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jscm.yxtyg.entity.Requirement;
import org.apache.ibatis.annotations.Mapper;

/**
 * 需求信息 Mapper 接口
 */
@Mapper
public interface RequirementMapper extends BaseMapper<Requirement> {
}
```

- [ ] **Step 3: 编译验证**

Run:
```bash
cd yxtyg-admin
mvn clean compile -DskipTests
```

Expected: BUILD SUCCESS

- [ ] **Step 4: Commit**

```bash
git add yxtyg-admin/src/main/java/com/jscm/yxtyg/entity/Requirement.java yxtyg-admin/src/main/java/com/jscm/yxtyg/mapper/RequirementMapper.java
git commit -m "feat: add Requirement entity and mapper"
```

---

### Task 3: 后端 DTO 与 VO

**Files:**
- Create: `yxtyg-admin/src/main/java/com/jscm/yxtyg/dto/RequirementImportDTO.java`
- Create: `yxtyg-admin/src/main/java/com/jscm/yxtyg/vo/RequirementImportResultVO.java`
- Create: `yxtyg-admin/src/main/java/com/jscm/yxtyg/vo/RequirementImportFailureVO.java`

**Interfaces:**
- Consumes: 无
- Produces: `RequirementImportDTO`（EasyExcel 行映射）、`RequirementImportResultVO`（导入结果）、`RequirementImportFailureVO`（失败明细）

- [ ] **Step 1: 创建 RequirementImportDTO**

创建 `yxtyg-admin/src/main/java/com/jscm/yxtyg/dto/RequirementImportDTO.java`：

```java
package com.jscm.yxtyg.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Data;

/**
 * 需求信息 Excel 导入 DTO
 *
 * Excel 表头：需求名称、需求描述、产品经理、归属系统、
 *          初核工作量（人天）、初核金额（元）、备注
 */
@Data
public class RequirementImportDTO {

    @ExcelProperty("需求名称")
    @ColumnWidth(30)
    private String requirementName;

    @ExcelProperty("需求描述")
    @ColumnWidth(50)
    private String requirementDesc;

    @ExcelProperty("产品经理")
    @ColumnWidth(15)
    private String productManager;

    @ExcelProperty("归属系统")
    @ColumnWidth(20)
    private String belongSystem;

    @ExcelProperty("初核工作量（人天）")
    @ColumnWidth(20)
    private String initialWorkload;

    @ExcelProperty("初核金额（元）")
    @ColumnWidth(20)
    private String initialAmount;

    @ExcelProperty("备注")
    @ColumnWidth(30)
    private String remark;
}
```

- [ ] **Step 2: 创建 RequirementImportFailureVO**

创建 `yxtyg-admin/src/main/java/com/jscm/yxtyg/vo/RequirementImportFailureVO.java`：

```java
package com.jscm.yxtyg.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 导入失败明细 VO
 */
@Data
public class RequirementImportFailureVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Excel 行号（从 2 开始，表头为第 1 行） */
    private Integer rowIndex;

    /** 错误字段名 */
    private String field;

    /** 错误原因 */
    private String reason;
}
```

- [ ] **Step 3: 创建 RequirementImportResultVO**

创建 `yxtyg-admin/src/main/java/com/jscm/yxtyg/vo/RequirementImportResultVO.java`：

```java
package com.jscm.yxtyg.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 需求信息导入结果 VO
 */
@Data
public class RequirementImportResultVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 是否全部成功 */
    private Boolean success;

    /** 总条数 */
    private Integer totalRows;

    /** 成功条数 */
    private Integer successCount;

    /** 失败条数 */
    private Integer failCount;

    /** 失败明细 */
    private List<RequirementImportFailureVO> failures = new ArrayList<>();
}
```

- [ ] **Step 4: 编译验证**

Run:
```bash
cd yxtyg-admin
mvn clean compile -DskipTests
```

Expected: BUILD SUCCESS

- [ ] **Step 5: Commit**

```bash
git add yxtyg-admin/src/main/java/com/jscm/yxtyg/dto/RequirementImportDTO.java yxtyg-admin/src/main/java/com/jscm/yxtyg/vo/RequirementImportFailureVO.java yxtyg-admin/src/main/java/com/jscm/yxtyg/vo/RequirementImportResultVO.java
git commit -m "feat: add Requirement import DTO and result VO"
```

---

### Task 4: Excel 模板下载接口

**Files:**
- Create: `yxtyg-admin/src/main/resources/template/requirement_import_template.xlsx`
- Modify: `yxtyg-admin/src/main/java/com/jscm/yxtyg/controller/RequirementController.java`（模板下载部分）

**Interfaces:**
- Consumes: `RequirementImportDTO` 的字段定义
- Produces: `GET /api/requirement/template` 接口，返回 `.xlsx` 文件流

- [ ] **Step 1: 生成并保存 Excel 模板文件**

可以通过一个临时 Java 程序生成，或在 `yxtyg-admin/src/main/resources/template/` 目录下直接创建。

创建目录：
```bash
mkdir -p yxtyg-admin/src/main/resources/template
```

生成模板文件。在 `yxtyg-admin` 下运行一个临时 main 方法生成文件（可以在测试目录临时添加，生成后删除；也可以手动用 Excel 创建）。

临时生成代码（可在测试目录执行）：

```java
package com.jscm.yxtyg;

import com.alibaba.excel.EasyExcel;
import com.jscm.yxtyg.dto.RequirementImportDTO;

import java.util.ArrayList;
import java.util.List;

public class TemplateGenerator {
    public static void main(String[] args) {
        String fileName = "src/main/resources/template/requirement_import_template.xlsx";
        List<RequirementImportDTO> list = new ArrayList<>();
        EasyExcel.write(fileName, RequirementImportDTO.class).sheet("需求信息导入模板").doWrite(list);
        System.out.println("模板生成成功：" + fileName);
    }
}
```

Run:
```bash
cd yxtyg-admin
mvn compile -DskipTests
mvn exec:java -Dexec.mainClass="com.jscm.yxtyg.TemplateGenerator" -Dexec.classpathScope=compile
```

Expected: 控制台输出 `模板生成成功：src/main/resources/template/requirement_import_template.xlsx`

- [ ] **Step 2: 创建 RequirementController 模板下载接口**

创建 `yxtyg-admin/src/main/java/com/jscm/yxtyg/controller/RequirementController.java`，先只实现模板下载：

```java
package com.jscm.yxtyg.controller;

import com.jscm.yxtyg.common.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;

/**
 * 需求信息控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/requirement")
public class RequirementController {

    /**
     * 下载需求信息导入模板
     */
    @GetMapping("/template")
    public void downloadTemplate(HttpServletResponse response) {
        log.info("下载需求信息导入模板");
        ClassPathResource resource = new ClassPathResource("template/requirement_import_template.xlsx");
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        try (InputStream inputStream = resource.getInputStream()) {
            String fileName = URLEncoder.encode("requirement_import_template.xlsx", "UTF-8").replaceAll("\\+", "%20");
            response.setHeader("Content-Disposition", "attachment; filename=" + fileName);
            byte[] buffer = new byte[1024];
            int len;
            while ((len = inputStream.read(buffer)) > 0) {
                response.getOutputStream().write(buffer, 0, len);
            }
            response.getOutputStream().flush();
        } catch (IOException e) {
            log.error("下载需求信息导入模板失败", e);
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        }
    }
}
```

- [ ] **Step 3: 编译并启动后端，测试模板下载**

Run:
```bash
cd yxtyg-admin
mvn clean compile -DskipTests
mvn spring-boot:run
```

在另一个终端测试：
```bash
curl -O -J http://localhost:10010/api/requirement/template
ls -la requirement_import_template.xlsx
```

Expected: 文件下载成功，大小大于 0。

- [ ] **Step 4: Commit**

```bash
git add yxtyg-admin/src/main/resources/template/requirement_import_template.xlsx yxtyg-admin/src/main/java/com/jscm/yxtyg/controller/RequirementController.java
git commit -m "feat: add requirement import template download"
```

---

### Task 5: 导入数据校验逻辑

**Files:**
- Create: `yxtyg-admin/src/main/java/com/jscm/yxtyg/util/RequirementImportValidator.java`
- Create: `yxtyg-admin/src/test/java/com/jscm/yxtyg/util/RequirementImportValidatorTest.java`

**Interfaces:**
- Consumes: `RequirementImportDTO`、`RequirementImportFailureVO`
- Produces: `validate(RequirementImportDTO dto, int rowIndex)` 方法，返回 `List<RequirementImportFailureVO>`

- [ ] **Step 1: 创建校验工具类**

创建 `yxtyg-admin/src/main/java/com/jscm/yxtyg/util/RequirementImportValidator.java`：

```java
package com.jscm.yxtyg.util;

import com.jscm.yxtyg.dto.RequirementImportDTO;
import com.jscm.yxtyg.vo.RequirementImportFailureVO;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 需求信息导入校验器
 */
public class RequirementImportValidator {

    public static List<RequirementImportFailureVO> validate(RequirementImportDTO dto, int rowIndex) {
        List<RequirementImportFailureVO> failures = new ArrayList<>();

        // 需求名称
        if (!StringUtils.hasText(dto.getRequirementName())) {
            failures.add(buildFailure(rowIndex, "需求名称", "不能为空"));
        } else if (dto.getRequirementName().length() > 200) {
            failures.add(buildFailure(rowIndex, "需求名称", "长度不能超过200字"));
        }

        // 产品经理
        if (!StringUtils.hasText(dto.getProductManager())) {
            failures.add(buildFailure(rowIndex, "产品经理", "不能为空"));
        } else if (dto.getProductManager().length() > 100) {
            failures.add(buildFailure(rowIndex, "产品经理", "长度不能超过100字"));
        }

        // 归属系统
        if (!StringUtils.hasText(dto.getBelongSystem())) {
            failures.add(buildFailure(rowIndex, "归属系统", "不能为空"));
        } else if (dto.getBelongSystem().length() > 100) {
            failures.add(buildFailure(rowIndex, "归属系统", "长度不能超过100字"));
        }

        // 初核工作量
        BigDecimal workload = parsePositiveDecimal(dto.getInitialWorkload(), "初核工作量（人天）", failures, rowIndex);

        // 初核金额
        BigDecimal amount = parsePositiveDecimal(dto.getInitialAmount(), "初核金额（元）", failures, rowIndex);

        // 备注
        if (StringUtils.hasText(dto.getRemark()) && dto.getRemark().length() > 500) {
            failures.add(buildFailure(rowIndex, "备注", "长度不能超过500字"));
        }

        return failures;
    }

    private static BigDecimal parsePositiveDecimal(String value, String fieldName,
                                                    List<RequirementImportFailureVO> failures, int rowIndex) {
        if (!StringUtils.hasText(value)) {
            failures.add(buildFailure(rowIndex, fieldName, "不能为空"));
            return null;
        }
        try {
            BigDecimal decimal = new BigDecimal(value.trim());
            if (decimal.compareTo(BigDecimal.ZERO) <= 0) {
                failures.add(buildFailure(rowIndex, fieldName, "必须大于0"));
                return null;
            }
            // 最多 2 位小数
            if (decimal.scale() > 2) {
                failures.add(buildFailure(rowIndex, fieldName, "最多保留2位小数"));
                return null;
            }
            return decimal;
        } catch (NumberFormatException e) {
            failures.add(buildFailure(rowIndex, fieldName, "必须是有效的数字"));
            return null;
        }
    }

    private static RequirementImportFailureVO buildFailure(int rowIndex, String field, String reason) {
        RequirementImportFailureVO failure = new RequirementImportFailureVO();
        failure.setRowIndex(rowIndex);
        failure.setField(field);
        failure.setReason(reason);
        return failure;
    }
}
```

- [ ] **Step 2: 编写单元测试**

创建 `yxtyg-admin/src/test/java/com/jscm/yxtyg/util/RequirementImportValidatorTest.java`：

```java
package com.jscm.yxtyg.util;

import com.jscm.yxtyg.dto.RequirementImportDTO;
import com.jscm.yxtyg.vo.RequirementImportFailureVO;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class RequirementImportValidatorTest {

    @Test
    public void testValidData() {
        RequirementImportDTO dto = new RequirementImportDTO();
        dto.setRequirementName("需求A");
        dto.setProductManager("张三");
        dto.setBelongSystem("CRM系统");
        dto.setInitialWorkload("5.5");
        dto.setInitialAmount("10000");

        List<RequirementImportFailureVO> failures = RequirementImportValidator.validate(dto, 2);
        assertTrue(failures.isEmpty());
    }

    @Test
    public void testEmptyRequiredFields() {
        RequirementImportDTO dto = new RequirementImportDTO();
        dto.setRequirementName("");
        dto.setProductManager(null);
        dto.setBelongSystem("   ");
        dto.setInitialWorkload("");
        dto.setInitialAmount("abc");

        List<RequirementImportFailureVO> failures = RequirementImportValidator.validate(dto, 3);
        assertEquals(5, failures.size());
    }

    @Test
    public void testNegativeNumber() {
        RequirementImportDTO dto = new RequirementImportDTO();
        dto.setRequirementName("需求B");
        dto.setProductManager("李四");
        dto.setBelongSystem("ERP系统");
        dto.setInitialWorkload("-1");
        dto.setInitialAmount("0");

        List<RequirementImportFailureVO> failures = RequirementImportValidator.validate(dto, 4);
        assertEquals(2, failures.size());
        assertEquals("必须大于0", failures.get(0).getReason());
    }

    @Test
    public void testScaleLimit() {
        RequirementImportDTO dto = new RequirementImportDTO();
        dto.setRequirementName("需求C");
        dto.setProductManager("王五");
        dto.setBelongSystem("OA系统");
        dto.setInitialWorkload("5.555");
        dto.setInitialAmount("100.12");

        List<RequirementImportFailureVO> failures = RequirementImportValidator.validate(dto, 5);
        assertEquals(1, failures.size());
        assertEquals("初核工作量（人天）", failures.get(0).getField());
    }
}
```

- [ ] **Step 3: 运行单元测试**

Run:
```bash
cd yxtyg-admin
mvn test -Dtest=RequirementImportValidatorTest
```

Expected: Tests run: 4, Failures: 0, Errors: 0

- [ ] **Step 4: Commit**

```bash
git add yxtyg-admin/src/main/java/com/jscm/yxtyg/util/RequirementImportValidator.java yxtyg-admin/src/test/java/com/jscm/yxtyg/util/RequirementImportValidatorTest.java
git commit -m "feat: add requirement import validation logic and tests"
```

---

### Task 6: 导入 Service 与 Controller

**Files:**
- Create: `yxtyg-admin/src/main/java/com/jscm/yxtyg/service/RequirementService.java`
- Create: `yxtyg-admin/src/main/java/com/jscm/yxtyg/service/impl/RequirementServiceImpl.java`
- Modify: `yxtyg-admin/src/main/java/com/jscm/yxtyg/controller/RequirementController.java`

**Interfaces:**
- Consumes: `RequirementImportDTO`、`RequirementImportValidator`、`RequirementMapper`、`Requirement` Entity
- Produces: `RequirementService.importExcel(MultipartFile file)` 方法，返回 `RequirementImportResultVO`

- [ ] **Step 1: 创建 RequirementService 接口**

创建 `yxtyg-admin/src/main/java/com/jscm/yxtyg/service/RequirementService.java`：

```java
package com.jscm.yxtyg.service;

import com.jscm.yxtyg.vo.RequirementImportResultVO;
import org.springframework.web.multipart.MultipartFile;

/**
 * 需求信息 Service 接口
 */
public interface RequirementService {

    /**
     * 批量导入需求信息
     *
     * @param file Excel 文件
     * @return 导入结果
     */
    RequirementImportResultVO importExcel(MultipartFile file);
}
```

- [ ] **Step 2: 创建 RequirementServiceImpl 实现类**

创建 `yxtyg-admin/src/main/java/com/jscm/yxtyg/service/impl/RequirementServiceImpl.java`：

```java
package com.jscm.yxtyg.service.impl;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.context.AnalysisContext;
import com.alibaba.excel.event.AnalysisEventListener;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.jscm.yxtyg.dto.RequirementImportDTO;
import com.jscm.yxtyg.entity.Requirement;
import com.jscm.yxtyg.mapper.RequirementMapper;
import com.jscm.yxtyg.service.RequirementService;
import com.jscm.yxtyg.util.RequirementImportValidator;
import com.jscm.yxtyg.vo.RequirementImportFailureVO;
import com.jscm.yxtyg.vo.RequirementImportResultVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 需求信息 Service 实现类
 */
@Slf4j
@Service
public class RequirementServiceImpl extends ServiceImpl<RequirementMapper, Requirement> implements RequirementService {

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RequirementImportResultVO importExcel(MultipartFile file) {
        log.info("开始导入需求信息 Excel，文件名：{}，大小：{}字节", file.getOriginalFilename(), file.getSize());

        RequirementImportResultVO result = new RequirementImportResultVO();

        // 校验文件类型
        String originalFilename = file.getOriginalFilename();
        if (originalFilename == null || (!originalFilename.toLowerCase().endsWith(".xlsx") && !originalFilename.toLowerCase().endsWith(".xls"))) {
            result.setSuccess(false);
            result.setTotalRows(0);
            result.setSuccessCount(0);
            result.setFailCount(1);
            result.getFailures().add(buildFailure(0, "文件", "仅支持 .xlsx 和 .xls 文件"));
            return result;
        }

        String batchNo = UUID.randomUUID().toString().replace("-", "");
        List<RequirementImportDTO> successList = new ArrayList<>();
        List<RequirementImportFailureVO> allFailures = new ArrayList<>();

        try {
            EasyExcel.read(file.getInputStream(), RequirementImportDTO.class, new AnalysisEventListener<RequirementImportDTO>() {
                private int rowIndex = 1; // 表头为第 1 行

                @Override
                public void invoke(RequirementImportDTO dto, AnalysisContext context) {
                    rowIndex++;
                    // 跳过完全空行
                    if (isEmptyRow(dto)) {
                        return;
                    }
                    List<RequirementImportFailureVO> failures = RequirementImportValidator.validate(dto, rowIndex);
                    if (failures.isEmpty()) {
                        successList.add(dto);
                    } else {
                        allFailures.addAll(failures);
                    }
                }

                @Override
                public void doAfterAllAnalysed(AnalysisContext context) {
                    log.info("Excel 解析完成，有效数据{}条，校验失败{}条", successList.size(), allFailures.size());
                }
            }).sheet().doRead();
        } catch (IOException e) {
            log.error("读取 Excel 文件失败", e);
            result.setSuccess(false);
            result.setTotalRows(0);
            result.setSuccessCount(0);
            result.setFailCount(1);
            result.getFailures().add(buildFailure(0, "文件", "读取失败：" + e.getMessage()));
            return result;
        }

        result.setTotalRows(successList.size() + allFailures.size());

        if (!allFailures.isEmpty()) {
            result.setSuccess(false);
            result.setSuccessCount(0);
            result.setFailCount(allFailures.size());
            result.setFailures(allFailures);
            return result;
        }

        if (successList.isEmpty()) {
            result.setSuccess(false);
            result.setSuccessCount(0);
            result.setFailCount(0);
            result.getFailures().add(buildFailure(0, "数据", "未读取到有效数据"));
            return result;
        }

        // 转换为实体并批量保存
        List<Requirement> entityList = new ArrayList<>();
        for (RequirementImportDTO dto : successList) {
            Requirement requirement = new Requirement();
            BeanUtils.copyProperties(dto, requirement);
            requirement.setInitialWorkload(new BigDecimal(dto.getInitialWorkload().trim()));
            requirement.setInitialAmount(new BigDecimal(dto.getInitialAmount().trim()));
            requirement.setStatus(0);
            requirement.setImportBatchNo(batchNo);
            requirement.setCreateTime(LocalDateTime.now());
            requirement.setUpdateTime(LocalDateTime.now());
            entityList.add(requirement);
        }

        boolean saved = this.saveBatch(entityList);
        if (!saved) {
            throw new RuntimeException("批量保存需求信息失败");
        }

        result.setSuccess(true);
        result.setSuccessCount(entityList.size());
        result.setFailCount(0);

        log.info("需求信息导入完成，批次号：{}，成功{}条", batchNo, entityList.size());
        return result;
    }

    private boolean isEmptyRow(RequirementImportDTO dto) {
        return !StringUtils.hasText(dto.getRequirementName())
                && !StringUtils.hasText(dto.getProductManager())
                && !StringUtils.hasText(dto.getBelongSystem())
                && !StringUtils.hasText(dto.getInitialWorkload())
                && !StringUtils.hasText(dto.getInitialAmount());
    }

    private RequirementImportFailureVO buildFailure(int rowIndex, String field, String reason) {
        RequirementImportFailureVO failure = new RequirementImportFailureVO();
        failure.setRowIndex(rowIndex);
        failure.setField(field);
        failure.setReason(reason);
        return failure;
    }
}
```

- [ ] **Step 3: 在 Controller 中增加导入接口**

修改 `yxtyg-admin/src/main/java/com/jscm/yxtyg/controller/RequirementController.java`，增加 `importExcel` 方法：

```java
package com.jscm.yxtyg.controller;

import com.jscm.yxtyg.common.Result;
import com.jscm.yxtyg.service.RequirementService;
import com.jscm.yxtyg.vo.RequirementImportResultVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;

/**
 * 需求信息控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/requirement")
public class RequirementController {

    @Autowired
    private RequirementService requirementService;

    /**
     * 下载需求信息导入模板
     */
    @GetMapping("/template")
    public void downloadTemplate(HttpServletResponse response) {
        // ... 保持 Task 4 的实现不变 ...
    }

    /**
     * 批量导入需求信息
     */
    @PostMapping("/import")
    public Result<RequirementImportResultVO> importExcel(@RequestParam("file") MultipartFile file) {
        log.info("批量导入需求信息，文件名：{}", file.getOriginalFilename());
        RequirementImportResultVO result = requirementService.importExcel(file);
        if (Boolean.FALSE.equals(result.getSuccess())) {
            return Result.success("导入失败，请修正后重新上传", result);
        }
        return Result.success("导入成功", result);
    }
}
```

- [ ] **Step 4: 编译验证**

Run:
```bash
cd yxtyg-admin
mvn clean compile -DskipTests
```

Expected: BUILD SUCCESS

- [ ] **Step 5: Commit**

```bash
git add yxtyg-admin/src/main/java/com/jscm/yxtyg/service/RequirementService.java yxtyg-admin/src/main/java/com/jscm/yxtyg/service/impl/RequirementServiceImpl.java yxtyg-admin/src/main/java/com/jscm/yxtyg/controller/RequirementController.java
git commit -m "feat: add requirement import service and controller"
```

---

### Task 7: 后端集成测试

**Files:**
- Create: `yxtyg-admin/src/test/java/com/jscm/yxtyg/service/RequirementServiceImplTest.java`
- Create: 测试资源目录下的 Excel 文件（通过代码动态生成）

**Interfaces:**
- Consumes: `RequirementService.importExcel(MultipartFile file)`、`RequirementMapper`
- Produces: 集成测试用例，验证导入成功/失败/文件类型错误等场景

- [ ] **Step 1: 创建集成测试基类**

创建 `yxtyg-admin/src/test/java/com/jscm/yxtyg/service/RequirementServiceImplTest.java`：

```java
package com.jscm.yxtyg.service;

import com.alibaba.excel.EasyExcel;
import com.jscm.yxtyg.dto.RequirementImportDTO;
import com.jscm.yxtyg.entity.Requirement;
import com.jscm.yxtyg.mapper.RequirementMapper;
import com.jscm.yxtyg.vo.RequirementImportResultVO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
public class RequirementServiceImplTest {

    @Autowired
    private RequirementService requirementService;

    @Autowired
    private RequirementMapper requirementMapper;

    @Test
    public void testImportSuccess() throws Exception {
        List<RequirementImportDTO> list = new ArrayList<>();
        RequirementImportDTO dto = new RequirementImportDTO();
        dto.setRequirementName("测试需求1");
        dto.setProductManager("张三");
        dto.setBelongSystem("CRM系统");
        dto.setInitialWorkload("5.5");
        dto.setInitialAmount("10000");
        list.add(dto);

        MockMultipartFile file = createExcelFile(list);
        RequirementImportResultVO result = requirementService.importExcel(file);

        assertTrue(result.getSuccess());
        assertEquals(1, result.getSuccessCount());
        assertEquals(0, result.getFailCount());

        List<Requirement> requirements = requirementMapper.selectList(null);
        assertEquals(1, requirements.size());
        assertEquals("测试需求1", requirements.get(0).getRequirementName());
        assertEquals(0, requirements.get(0).getStatus());
    }

    @Test
    public void testImportWithValidationError() throws Exception {
        List<RequirementImportDTO> list = new ArrayList<>();
        RequirementImportDTO dto = new RequirementImportDTO();
        dto.setRequirementName(""); // 必填为空
        dto.setProductManager("李四");
        dto.setBelongSystem("ERP系统");
        dto.setInitialWorkload("-1"); // 负数
        dto.setInitialAmount("10000");
        list.add(dto);

        MockMultipartFile file = createExcelFile(list);
        RequirementImportResultVO result = requirementService.importExcel(file);

        assertFalse(result.getSuccess());
        assertEquals(0, result.getSuccessCount());
        assertTrue(result.getFailCount() > 0);

        List<Requirement> requirements = requirementMapper.selectList(null);
        assertEquals(0, requirements.size()); // 整批回滚
    }

    @Test
    public void testImportInvalidFileType() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "test.txt", "text/plain", "invalid content".getBytes());
        RequirementImportResultVO result = requirementService.importExcel(file);

        assertFalse(result.getSuccess());
        assertEquals(1, result.getFailCount());
    }

    private MockMultipartFile createExcelFile(List<RequirementImportDTO> list) throws Exception {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        EasyExcel.write(outputStream, RequirementImportDTO.class)
                .sheet("需求信息")
                .doWrite(list);
        return new MockMultipartFile(
                "file", "test.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                new ByteArrayInputStream(outputStream.toByteArray()));
    }
}
```

- [ ] **Step 2: 运行集成测试**

Run:
```bash
cd yxtyg-admin
mvn test -Dtest=RequirementServiceImplTest
```

Expected: Tests run: 3, Failures: 0, Errors: 0

- [ ] **Step 3: Commit**

```bash
git add yxtyg-admin/src/test/java/com/jscm/yxtyg/service/RequirementServiceImplTest.java
git commit -m "test: add requirement import integration tests"
```

---

### Task 8: 前端 API 封装

**Files:**
- Create: `yxtyg-web/src/api/requirement.js`

**Interfaces:**
- Consumes: `src/utils/request.js`
- Produces: `downloadTemplate()` 函数

- [ ] **Step 1: 创建 requirement.js**

创建 `yxtyg-web/src/api/requirement.js`：

```js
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
```

- [ ] **Step 2: Commit**

```bash
git add yxtyg-web/src/api/requirement.js
git commit -m "feat: add requirement frontend api"
```

---

### Task 9: 前端导入页面

**Files:**
- Create: `yxtyg-web/src/views/Requirement.vue`

**Interfaces:**
- Consumes: `downloadTemplate()` API、`el-upload` 组件
- Produces: `/requirement` 页面，支持模板下载和 Excel 导入

- [ ] **Step 1: 创建 Requirement.vue**

创建 `yxtyg-web/src/views/Requirement.vue`：

```vue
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

      <el-card shadow="never" style="margin-top: 15px; background-color: #f5f7fa">
        <div class="tips-title">导入说明</div>
        <ul class="tips-list">
          <li>仅支持 .xlsx 和 .xls 格式的 Excel 文件</li>
          <li>请使用「下载模板」获取标准导入模板</li>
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
      const { totalRows, successCount, failCount } = this.importResult
      return `共 ${totalRows} 条，成功 ${successCount} 条，失败 ${failCount} 条`
    }
  },
  methods: {
    handleDownloadTemplate() {
      this.downloadLoading = true
      downloadTemplate().then(res => {
        const blob = new Blob([res], { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' })
        const link = document.createElement('a')
        link.href = URL.createObjectURL(blob)
        link.download = 'requirement_import_template.xlsx'
        document.body.appendChild(link)
        link.click()
        document.body.removeChild(link)
        URL.revokeObjectURL(link.href)
        this.$message.success('模板下载成功')
      }).catch(() => {
        this.$message.error('模板下载失败')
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
      } else {
        this.$message.error(res.message || '导入失败')
      }
    },
    handleImportError() {
      this.$message.error('导入请求失败')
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
```

- [ ] **Step 2: Commit**

```bash
git add yxtyg-web/src/views/Requirement.vue
git commit -m "feat: add requirement import page"
```

---

### Task 10: 前端路由与菜单

**Files:**
- Modify: `yxtyg-web/src/router/index.js`
- Modify: `yxtyg-web/src/App.vue`

**Interfaces:**
- Consumes: `Requirement.vue` 页面
- Produces: 可访问的 `/requirement` 路由和侧边栏菜单

- [ ] **Step 1: 在 router/index.js 新增路由**

在 `yxtyg-web/src/router/index.js` 的 routes 数组中，在 `/workorder` 路由之后添加：

```js
{
  path: '/requirement',
  name: 'Requirement',
  component: () => import('../views/Requirement.vue'),
  meta: { title: '需求信息管理' }
}
```

- [ ] **Step 2: 在 App.vue 新增菜单项**

在 `yxtyg-web/src/App.vue` 的「数据管理」子菜单中，在 `/workorder` 菜单项之后添加：

```vue
<el-menu-item index="/requirement">
  <i class="el-icon-s-order"></i>
  <span>需求信息管理</span>
</el-menu-item>
```

- [ ] **Step 3: 启动前端验证**

Run:
```bash
cd yxtyg-web
npm run serve
```

Expected: 启动成功后，访问 `http://localhost:10011/#/requirement`，页面正常显示「需求信息导入」标题、下载模板按钮和批量导入按钮。

- [ ] **Step 4: Commit**

```bash
git add yxtyg-web/src/router/index.js yxtyg-web/src/App.vue
git commit -m "feat: add requirement route and menu"
```

---

### Task 11: 联调验证

**Files:**
- 无新增文件，验证所有已有功能

**Interfaces:**
- Consumes: 完整的前后端代码
- Produces: 可运行的「需求信息批量导入」端到端功能

- [ ] **Step 1: 确保后端已启动**

Run:
```bash
cd yxtyg-admin
mvn spring-boot:run
```

Expected: 后端启动在 `http://localhost:10010`

- [ ] **Step 2: 确保前端已启动**

Run:
```bash
cd yxtyg-web
npm run serve
```

Expected: 前端启动在 `http://localhost:10011`

- [ ] **Step 3: 端到端验证清单**

1. 打开 `http://localhost:10011/#/requirement`
2. 点击「下载模板」，确认下载 `requirement_import_template.xlsx`
3. 在模板中填写 3 条有效数据，保存
4. 点击「批量导入」，选择填写好的 Excel，确认提示「导入成功」
5. 登录 MySQL 验证数据已写入：
   ```bash
   docker exec -i local-mysql mysql -uroot -p123456 yxtyg_db -e "SELECT requirement_name, product_manager, status FROM t_requirement;"
   ```
   Expected: 显示 3 条 status=0 的记录
6. 故意填写错误数据（如负数工作量、空需求名称），重新上传
7. 确认提示「导入失败」，显示具体行号和错误原因，数据库记录数不变

- [ ] **Step 4: 运行全部测试**

Run:
```bash
cd yxtyg-admin
mvn test
```

Expected: BUILD SUCCESS，所有测试通过

- [ ] **Step 5: Commit（最终汇总）**

```bash
git add .
git commit -m "feat: complete requirement batch import feature"
```

---

## Self-Review

### 1. Spec Coverage

对照 Spec 文档 `docs/superpowers/specs/2026-06-26-requirement-import-design.md` 逐条检查：

| Spec 要求 | 覆盖任务 |
|---|---|
| 新增「需求信息」模块 | Task 1、Task 9、Task 10 |
| 提供标准 Excel 导入模板下载 | Task 4 |
| 支持 Excel 批量导入 | Task 3、Task 5、Task 6 |
| 导入时进行数据校验 | Task 5 |
| 失败时返回具体行号和错误原因 | Task 5、Task 6 |
| 导入成功后生成「待填写」状态记录 | Task 6 |
| 表结构同步到 init.sql 和 docs | Task 1 |
| 前端使用 `.page-container` + `.page-card` 规范 | Task 9 |
| 测试策略（单元测试 + 集成测试） | Task 5、Task 7 |

无遗漏。

### 2. Placeholder Scan

在计划中搜索以下占位符，未发现：
- TBD / TODO / 待补充 / 待确定 / 暂定
- "Add appropriate error handling"
- "Write tests for the above"（无实际测试代码）
- "Similar to Task N"

### 3. Type Consistency

- `RequirementImportDTO` 字段名与 `Requirement` Entity 字段名一致（通过 `BeanUtils.copyProperties` 映射）
- `RequirementImportResultVO.success` 为 `Boolean`，Controller 中通过 `Boolean.FALSE.equals(result.getSuccess())` 判断
- `status` 字段统一为 `Integer`，值 0/1/2
- `initialWorkload` / `initialAmount` 在 Entity 中为 `BigDecimal`，在 DTO 中为 `String`，在 Service 中转换

### 4. 风险点

- `BeanUtils.copyProperties` 不会自动转换 `BigDecimal`，Service 中已手动转换 `initialWorkload` 和 `initialAmount`
- 模板文件 `requirement_import_template.xlsx` 需要通过临时程序生成后提交到 Git
- 前端 `el-upload` 使用 `action="/api/requirement/import"`，开发环境代理规则已确认 `/api` → `http://localhost:10010`
