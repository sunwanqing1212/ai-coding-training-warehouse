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
