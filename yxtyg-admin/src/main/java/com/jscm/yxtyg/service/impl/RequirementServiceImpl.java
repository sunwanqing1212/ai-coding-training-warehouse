package com.jscm.yxtyg.service.impl;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.context.AnalysisContext;
import com.alibaba.excel.event.AnalysisEventListener;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.jscm.yxtyg.dto.RequirementImportDTO;
import com.jscm.yxtyg.entity.Requirement;
import com.jscm.yxtyg.exception.InvalidFileTypeException;
import com.jscm.yxtyg.mapper.RequirementMapper;
import com.jscm.yxtyg.service.RequirementService;
import com.jscm.yxtyg.util.RequirementImportValidator;
import com.jscm.yxtyg.vo.RequirementImportFailureVO;
import com.jscm.yxtyg.vo.RequirementImportResultVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 需求信息 Service 实现类
 */
@Slf4j
@Service
public class RequirementServiceImpl extends ServiceImpl<RequirementMapper, Requirement> implements RequirementService {

    @Value("${requirement.import.max-rows:1000}")
    private int maxRows;

    @Autowired
    @Lazy
    private RequirementServiceImpl self;

    @Override
    public RequirementImportResultVO importExcel(MultipartFile file, String createBy) {
        log.info("开始导入需求信息 Excel，文件名：{}，大小：{}字节", file.getOriginalFilename(), file.getSize());

        RequirementImportResultVO result = new RequirementImportResultVO();

        // 校验文件类型
        String originalFilename = file.getOriginalFilename();
        if (originalFilename == null
                || (!originalFilename.toLowerCase().endsWith(".xlsx")
                && !originalFilename.toLowerCase().endsWith(".xls"))) {
            throw new InvalidFileTypeException("仅支持 .xlsx 和 .xls 文件");
        }

        String batchNo = UUID.randomUUID().toString().replace("-", "");
        List<RowData> successRows = new ArrayList<>();
        List<RequirementImportFailureVO> allFailures = new ArrayList<>();

        try {
            EasyExcel.read(file.getInputStream(), RequirementImportDTO.class, new AnalysisEventListener<RequirementImportDTO>() {
                private int rowIndex = 1; // 表头为第 1 行

                @Override
                public void invoke(RequirementImportDTO dto, AnalysisContext context) {
                    rowIndex++;
                    // 跳过完全空行（不计入导入上限）
                    if (isEmptyRow(dto)) {
                        return;
                    }
                    List<RequirementImportFailureVO> failures = RequirementImportValidator.validate(dto, rowIndex);
                    if (failures.isEmpty()) {
                        successRows.add(new RowData(rowIndex, dto));
                    } else {
                        allFailures.addAll(failures);
                    }
                }

                @Override
                public void doAfterAllAnalysed(AnalysisContext context) {
                    log.info("Excel 解析完成，有效数据{}条，校验失败{}处", successRows.size(), allFailures.size());
                }
            }).sheet().doRead();
        } catch (IOException e) {
            log.error("读取 Excel 文件失败", e);
            return buildFailureResult(0, 0, 1, "文件", "读取失败：" + e.getMessage());
        }

        int failRowCount = (int) allFailures.stream()
                .map(RequirementImportFailureVO::getRowIndex)
                .distinct()
                .count();
        int errorCount = allFailures.size();

        // 超过单次导入上限
        if (successRows.size() + failRowCount > maxRows) {
            return buildFailureResult(0, failRowCount, errorCount, "数据",
                    "单次导入不能超过 " + maxRows + " 条");
        }

        // 存在校验错误时直接返回，不写库
        if (!allFailures.isEmpty()) {
            return buildFailureResult(0, failRowCount, errorCount, allFailures);
        }

        if (successRows.isEmpty()) {
            return buildFailureResult(0, 0, 1, "数据", "未读取到有效数据");
        }

        // 去重检查：业务唯一键（需求名称 + 产品经理 + 归属系统）
        List<RequirementImportFailureVO> duplicateFailures = checkDuplicates(successRows);
        if (!duplicateFailures.isEmpty()) {
            allFailures.addAll(duplicateFailures);
            failRowCount = (int) allFailures.stream()
                    .map(RequirementImportFailureVO::getRowIndex)
                    .distinct()
                    .count();
            return buildFailureResult(0, failRowCount, allFailures.size(), allFailures);
        }

        // 转换为实体并批量保存
        List<Requirement> entityList = new ArrayList<>();
        for (RowData row : successRows) {
            RequirementImportDTO dto = row.dto;
            Requirement requirement = new Requirement();
            BeanUtils.copyProperties(dto, requirement);
            requirement.setInitialWorkload(new BigDecimal(dto.getInitialWorkload().trim()));
            requirement.setInitialAmount(new BigDecimal(dto.getInitialAmount().trim()));
            requirement.setStatus(0);
            requirement.setImportBatchNo(batchNo);
            requirement.setCreateBy(createBy);
            requirement.setCreateTime(LocalDateTime.now());
            requirement.setUpdateTime(LocalDateTime.now());
            entityList.add(requirement);
        }

        try {
            self.saveRequirements(entityList);
        } catch (Exception e) {
            log.error("批量保存需求信息失败", e);
            return buildFailureResult(0, successRows.size(), successRows.size(), "保存",
                    "保存失败，请重试");
        }

        result.setSuccess(true);
        result.setTotalRows(successRows.size());
        result.setSuccessCount(successRows.size());
        result.setFailCount(0);
        result.setErrorCount(0);

        log.info("需求信息导入完成，批次号：{}，成功{}条", batchNo, entityList.size());
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public void saveRequirements(List<Requirement> entities) {
        boolean saved = this.saveBatch(entities);
        if (!saved) {
            throw new RuntimeException("批量保存需求信息失败");
        }
    }

    private List<RequirementImportFailureVO> checkDuplicates(List<RowData> successRows) {
        List<RequirementImportFailureVO> duplicateFailures = new ArrayList<>();
        Map<String, List<RowData>> grouped = new HashMap<>();

        for (RowData row : successRows) {
            String key = buildUniqueKey(row.dto);
            grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(row);
        }

        for (Map.Entry<String, List<RowData>> entry : grouped.entrySet()) {
            List<RowData> rows = entry.getValue();
            boolean exists = rows.size() > 1;
            if (!exists) {
                RowData row = rows.get(0);
                long count = baseMapper.selectCount(Wrappers.<Requirement>lambdaQuery()
                        .eq(Requirement::getRequirementName, StringUtils.trimWhitespace(row.dto.getRequirementName()))
                        .eq(Requirement::getProductManager, StringUtils.trimWhitespace(row.dto.getProductManager()))
                        .eq(Requirement::getBelongSystem, StringUtils.trimWhitespace(row.dto.getBelongSystem())));
                exists = count > 0;
            }
            if (exists) {
                for (RowData row : rows) {
                    duplicateFailures.add(buildFailure(row.rowIndex, "需求名称/产品经理/归属系统", "该需求已存在"));
                }
            }
        }

        return duplicateFailures;
    }

    private String buildUniqueKey(RequirementImportDTO dto) {
        return StringUtils.trimWhitespace(dto.getRequirementName()) + "|"
                + StringUtils.trimWhitespace(dto.getProductManager()) + "|"
                + StringUtils.trimWhitespace(dto.getBelongSystem());
    }

    private boolean isEmptyRow(RequirementImportDTO dto) {
        return !StringUtils.hasText(dto.getRequirementName())
                && !StringUtils.hasText(dto.getRequirementDesc())
                && !StringUtils.hasText(dto.getProductManager())
                && !StringUtils.hasText(dto.getBelongSystem())
                && !StringUtils.hasText(dto.getInitialWorkload())
                && !StringUtils.hasText(dto.getInitialAmount())
                && !StringUtils.hasText(dto.getRemark());
    }

    private RequirementImportFailureVO buildFailure(int rowIndex, String field, String reason) {
        RequirementImportFailureVO failure = new RequirementImportFailureVO();
        failure.setRowIndex(rowIndex);
        failure.setField(field);
        failure.setReason(reason);
        return failure;
    }

    private RequirementImportResultVO buildFailureResult(int successCount, int failRowCount,
                                                         int errorCount, String field, String reason) {
        List<RequirementImportFailureVO> failures = new ArrayList<>();
        failures.add(buildFailure(0, field, reason));
        return buildFailureResult(successCount, failRowCount, errorCount, failures);
    }

    private RequirementImportResultVO buildFailureResult(int successCount, int failRowCount,
                                                         int errorCount, List<RequirementImportFailureVO> failures) {
        RequirementImportResultVO result = new RequirementImportResultVO();
        result.setSuccess(false);
        result.setTotalRows(successCount + failRowCount);
        result.setSuccessCount(successCount);
        result.setFailCount(failRowCount);
        result.setErrorCount(errorCount);
        result.setFailures(failures);
        return result;
    }

    private static class RowData {
        private final int rowIndex;
        private final RequirementImportDTO dto;

        RowData(int rowIndex, RequirementImportDTO dto) {
            this.rowIndex = rowIndex;
            this.dto = dto;
        }
    }
}
