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

    /** 失败条数（按行去重） */
    private Integer failCount;

    /** 错误条数（含同一行内的多处错误） */
    private Integer errorCount;

    /** 失败明细 */
    private List<RequirementImportFailureVO> failures = new ArrayList<>();
}
