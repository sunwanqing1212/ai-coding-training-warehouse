package com.jscm.yxtyg.util;

import com.alibaba.excel.EasyExcel;
import com.jscm.yxtyg.dto.RequirementImportDTO;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * 需求信息导入模板生成器。
 *
 * 运行后会根据 {@link RequirementImportDTO} 的字段定义（含列顺序、列宽、表头名称）
 * 重新生成 {@code src/main/resources/template/requirement_import_template.xlsx}。
 * 生成的模板包含一行示例数据，方便用户参考填写。
 */
public class RequirementTemplateGenerator {

    public static void main(String[] args) {
        String projectBase = System.getProperty("user.dir");
        String fileName = projectBase + File.separator
                + "src" + File.separator
                + "main" + File.separator
                + "resources" + File.separator
                + "template" + File.separator
                + "requirement_import_template.xlsx";

        List<RequirementImportDTO> list = new ArrayList<>();
        RequirementImportDTO example = new RequirementImportDTO();
        example.setRequirementName("示例需求-智慧中台能力升级");
        example.setRequirementDesc("用于演示的标准示例数据，导入前请删除或替换为实际内容");
        example.setProductManager("张三");
        example.setBelongSystem("CRM系统");
        example.setInitialWorkload("10.50");
        example.setInitialAmount("50000.00");
        example.setRemark("示例行，正式导入时请删除");
        list.add(example);

        EasyExcel.write(fileName, RequirementImportDTO.class)
                .sheet("需求信息导入模板")
                .doWrite(list);

        System.out.println("模板生成成功：" + fileName);
    }
}
