package com.jscm.yxtyg.util;

import com.alibaba.excel.EasyExcel;
import com.jscm.yxtyg.dto.RequirementImportDTO;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * 生成浏览器验收测试用的 Excel 文件
 */
public class AcceptanceTestDataGenerator {

    public static void main(String[] args) {
        String dir = "C:/Users/sunwq/Documents/C-626/AI-coding-shizhankanban/.acceptance";
        File dirFile = new File(dir);
        if (!dirFile.exists()) {
            dirFile.mkdirs();
        }

        // 有效数据
        List<RequirementImportDTO> validList = new ArrayList<>();
        RequirementImportDTO valid = new RequirementImportDTO();
        valid.setRequirementName("验收测试需求" + System.currentTimeMillis());
        valid.setRequirementDesc("这是一个验收测试用的需求描述");
        valid.setProductManager("验收经理");
        valid.setBelongSystem("验收系统");
        valid.setInitialWorkload("8.5");
        valid.setInitialAmount("50000");
        valid.setRemark("验收备注");
        validList.add(valid);
        EasyExcel.write(dir + "/valid_requirement.xlsx", RequirementImportDTO.class)
                .sheet("需求信息").doWrite(validList);
        System.out.println("生成有效文件：" + dir + "/valid_requirement.xlsx");

        // 无效数据：必填为空、数值错误
        List<RequirementImportDTO> invalidList = new ArrayList<>();
        RequirementImportDTO invalid = new RequirementImportDTO();
        invalid.setRequirementName("");
        invalid.setProductManager("测试经理");
        invalid.setBelongSystem("测试系统");
        invalid.setInitialWorkload("-1");
        invalid.setInitialAmount("abc");
        invalidList.add(invalid);
        EasyExcel.write(dir + "/invalid_requirement.xlsx", RequirementImportDTO.class)
                .sheet("需求信息").doWrite(invalidList);
        System.out.println("生成无效文件：" + dir + "/invalid_requirement.xlsx");
    }
}
