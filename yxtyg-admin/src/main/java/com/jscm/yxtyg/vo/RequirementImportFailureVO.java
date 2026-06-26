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
