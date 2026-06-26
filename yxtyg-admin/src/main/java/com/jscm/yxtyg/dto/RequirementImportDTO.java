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
