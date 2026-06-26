package com.jscm.yxtyg.service;

import com.alibaba.excel.EasyExcel;
import com.jscm.yxtyg.dto.RequirementImportDTO;
import com.jscm.yxtyg.entity.Requirement;
import com.jscm.yxtyg.mapper.RequirementMapper;
import com.jscm.yxtyg.exception.InvalidFileTypeException;
import com.jscm.yxtyg.vo.RequirementImportResultVO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(locations = "classpath:application-test.yml")
public class RequirementServiceImplTest {

    @Autowired
    private RequirementService requirementService;

    @Autowired
    private RequirementMapper requirementMapper;

    @Transactional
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
        RequirementImportResultVO result = requirementService.importExcel(file, "system");

        assertTrue(result.getSuccess());
        assertEquals(1, result.getSuccessCount());
        assertEquals(0, result.getFailCount());
        assertEquals(0, result.getErrorCount());

        List<Requirement> requirements = requirementMapper.selectList(null);
        assertEquals(1, requirements.size());
        assertEquals("测试需求1", requirements.get(0).getRequirementName());
        assertEquals(0, requirements.get(0).getStatus());
    }

    @Transactional
    @Test
    public void testImportWithValidationError() throws Exception {
        long countBefore = requirementMapper.selectCount(null);

        List<RequirementImportDTO> list = new ArrayList<>();
        RequirementImportDTO dto = new RequirementImportDTO();
        dto.setRequirementName(""); // 必填为空
        dto.setProductManager("李四");
        dto.setBelongSystem("ERP系统");
        dto.setInitialWorkload("-1"); // 负数
        dto.setInitialAmount("10000");
        list.add(dto);

        MockMultipartFile file = createExcelFile(list);
        RequirementImportResultVO result = requirementService.importExcel(file, "system");

        assertFalse(result.getSuccess());
        assertEquals(0, result.getSuccessCount());
        assertEquals(1, result.getFailCount());
        assertTrue(result.getErrorCount() >= 2);

        long countAfter = requirementMapper.selectCount(null);
        assertEquals(countBefore, countAfter); // 未写入任何数据
    }

    @Test
    public void testImportInvalidFileType() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "test.txt", "text/plain", "invalid content".getBytes());
        assertThrows(InvalidFileTypeException.class, () -> requirementService.importExcel(file, "system"));
    }

    @Transactional
    @Test
    public void testImportEmptySheet() throws Exception {
        MockMultipartFile file = createExcelFile(new ArrayList<>());
        RequirementImportResultVO result = requirementService.importExcel(file, "system");

        assertFalse(result.getSuccess());
        assertEquals(0, result.getSuccessCount());
        assertTrue(result.getFailures().stream()
                .anyMatch(failure -> failure.getReason().contains("未读取到有效数据")));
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
