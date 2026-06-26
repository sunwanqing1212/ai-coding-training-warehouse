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
            // TODO: 当前系统无认证上下文，临时使用 system；接入登录后替换为实际导入人
            requirement.setCreateBy("system");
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
