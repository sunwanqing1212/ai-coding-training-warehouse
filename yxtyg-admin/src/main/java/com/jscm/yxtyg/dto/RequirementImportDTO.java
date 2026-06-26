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

    @ExcelProperty(index = 0, value = "需求名称")
    @ColumnWidth(30)
    private String requirementName;

    @ExcelProperty(index = 1, value = "需求描述")
    @ColumnWidth(50)
    private String requirementDesc;

    @ExcelProperty(index = 2, value = "产品经理")
    @ColumnWidth(15)
    private String productManager;

    @ExcelProperty(index = 3, value = "归属系统")
    @ColumnWidth(20)
    private String belongSystem;

    @ExcelProperty(index = 4, value = "初核工作量（人天）")
    @ColumnWidth(20)
    private String initialWorkload;

    @ExcelProperty(index = 5, value = "初核金额（元）")
    @ColumnWidth(20)
    private String initialAmount;

    @ExcelProperty(index = 6, value = "备注")
    @ColumnWidth(30)
    private String remark;
}
